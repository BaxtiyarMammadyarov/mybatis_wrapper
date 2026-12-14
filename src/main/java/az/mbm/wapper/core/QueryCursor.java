package az.mbm.wapper.core;

import org.apache.ibatis.cursor.Cursor;

import java.io.Closeable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Böyük nəticəni sətir-sətir oxumaq üçün MyBatis {@link Cursor} üzərində örtük. Sətirlər yaddaşa birdəfəlik
 * yüklənmir: hər sətir iterasiya zamanı DB-dən oxunur və elə o anda DTO-ya çevrilir (lazy).
 *
 * <p><b>Mütləq bağlanmalıdır</b> (bağlantı / ResultSet açıq qalmasın deyə): try-with-resources ilə istifadə edin.
 * <pre>
 * try (QueryCursor&lt;CashFlowDto&gt; cursor = MyBatisQuery.from(CashFlow.TABLE_NAME)
 *         .filter(CashFlow.STATUS, Op.EQUAL, "A")
 *         .cursor(CashFlowDto.class)) {
 *     for (CashFlowDto dto : cursor) {
 *         writer.write(dto);
 *     }
 * }
 * </pre>
 * Bağlamağı özünüz idarə etmək istəmirsinizsə: {@code MyBatisQuery.forEach(Dto.class, dto -> ...)}.
 *
 * <ul>
 *   <li>Bir dəfə iterasiya oluna bilər (ikinci {@code iterator()} / {@code stream()} çağırışı IllegalStateException).</li>
 *   <li>{@link #stream()} qaytarılan Stream bağlananda cursor da bağlanır: {@code try (Stream<T> s = cursor.stream())}.</li>
 *   <li>Spring-də aktiv transaction (@Transactional, readOnly = true da olar) tələb olunur: transaction olmadan
 *       SqlSessionTemplate session-u (və cursor-u) sorğu bitən kimi bağlayır.</li>
 *   <li>Thread-safe deyil; bir thread-də istifadə edin.</li>
 * </ul>
 *
 * @param <T> hər sətrin çevrildiyi tip ({@link Row}, DTO və s.)
 */
public final class QueryCursor<T> implements Closeable, Iterable<T> {

    private final Cursor<Map<String, Object>> cursor;
    private final Function<? super Row, ? extends T> mapper;
    private final long startNanos = System.nanoTime();
    private long fetched;
    private boolean iteratorTaken;
    private boolean closed;

    QueryCursor(Cursor<Map<String, Object>> cursor, Function<? super Row, ? extends T> mapper) {
        this.cursor = cursor;
        this.mapper = mapper;
    }

    /**
     * Sətirləri lazy çevirən iterator. Yalnız bir dəfə alına bilər. Hər sətir mapper funksiyasına
     * {@link Row} kimi (açarlar camelCase) verilir; bütün sütunları NULL olan sətir boş Row kimi verilir.
     */
    @Override
    public Iterator<T> iterator() {
        if (closed) {
            throw new IllegalStateException("Cursor artıq bağlanıb");
        }
        if (iteratorTaken) {
            throw new IllegalStateException("Cursor yalnız bir dəfə iterasiya oluna bilər");
        }
        iteratorTaken = true;
        Iterator<Map<String, Object>> rows = cursor.iterator();
        return new Iterator<T>() {
            @Override
            public boolean hasNext() {
                return !closed && rows.hasNext();
            }

            @Override
            public T next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                Row row = Row.fromColumns(rows.next());
                fetched++;
                return mapper.apply(row != null ? row : new Row());
            }
        };
    }

    /**
     * Sətirləri Stream kimi qaytarır. Stream bağlananda cursor da bağlanır, ona görə try-with-resources ilə:
     * <pre>
     * try (Stream&lt;CashFlowDto&gt; s = query.cursor(CashFlowDto.class).stream()) {
     *     s.filter(...).forEach(...);
     * }
     * </pre>
     */
    public Stream<T> stream() {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(iterator(), Spliterator.ORDERED), false)
                .onClose(this::close);
    }

    /** İndiyə qədər oxunmuş sətir sayı */
    public long getFetchedCount() {
        return fetched;
    }

    /** Bağlanmayıb və sətirlər hələ tükənməyib (sonuncu sətirdən sonra MyBatis cursor-u özü bağlayır) */
    public boolean isOpen() {
        return !closed && !cursor.isConsumed();
    }

    /** Bütün sətirlər oxunubmu */
    public boolean isConsumed() {
        return cursor.isConsumed();
    }

    /** Cursor-u (ResultSet və statement-i) bağlayır. Təkrar çağırmaq təhlükəsizdir. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            cursor.close();
        } catch (IOException e) {
            throw new UncheckedIOException("Cursor bağlana bilmədi", e);
        } finally {
            SqlLogging.logResult("cursor", (System.nanoTime() - startNanos) / 1_000_000, fetched + " rows");
        }
    }
}
