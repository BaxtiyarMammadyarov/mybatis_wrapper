package az.mbm.wapper.core;

import org.apache.ibatis.session.SqlSession;

import java.sql.SQLException;

/**
 * Pessimistic kilid yalnız transaction daxilində mənalıdır: transaction yoxdursa (autocommit) kilid
 * SELECT bitən kimi azad olunur və heç nəyi qorumur. Bu sinif belə səhvi DB-yə getmədən tutur.
 *
 * - Spring (SqlSessionTemplate): aktiv, read-only olmayan Spring transaction-ı (@Transactional) tələb olunur.
 * - Adi SqlSession: bağlantı autocommit rejimində olmamalıdır (factory.openSession() default olaraq belədir).
 */
final class TransactionGuard {

    private TransactionGuard() {
    }

    static void requireTransaction(SqlSession session, String what) {
        if (isSpringManaged(session)) {
            SpringTx.require(what);
            return;
        }
        try {
            if (session.getConnection().getAutoCommit()) {
                throw new IllegalStateException(what + " transaction tələb edir, amma bağlantı autocommit rejimindədir: "
                        + "kilid dərhal azad olunardı. factory.openSession() (autocommit=false) istifadə edin "
                        + "və işin sonunda session.commit() çağırın.");
            }
        } catch (SQLException e) {
            // autocommit vəziyyəti oxuna bilmədi - yoxlamanı DB-yə buraxırıq
        }
    }

    /**
     * Cursor üçün: Spring-də (SqlSessionTemplate) aktiv transaction lazımdır, read-only da olar. Transaction olmadan
     * SqlSessionTemplate session-u sorğu bitən kimi bağlayır və cursor ilk sətirdə "already closed" xətası verir.
     * Adi SqlSession-da yoxlama yoxdur: cursor session bağlanana qədər açıqdır.
     */
    static void requireReadTransaction(SqlSession session, String what) {
        if (isSpringManaged(session)) {
            SpringTx.requireActive(what);
        }
    }

    private static boolean isSpringManaged(SqlSession session) {
        for (Class<?> c = session.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().equals("org.mybatis.spring.SqlSessionTemplate")) {
                return true;
            }
        }
        return false;
    }

    /** Spring sinifləri yalnız Spring istifadə olunanda yüklənsin deyə ayrıca sinifdə */
    private static final class SpringTx {
        static void requireActive(String what) {
            if (!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
                throw new IllegalStateException(what + " yalnız transaction daxilində işləyir: metodu @Transactional edin "
                        + "(@Transactional(readOnly = true) kifayətdir). Transaction olmadan session sorğu bitən kimi "
                        + "bağlanır və cursor oxuna bilmir.");
            }
        }

        static void require(String what) {
            if (!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
                throw new IllegalStateException(what + " yalnız transaction daxilində işləyir: metodu @Transactional edin. "
                        + "Transaction olmadan kilid SELECT bitən kimi azad olunur.");
            }
            if (org.springframework.transaction.support.TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
                throw new IllegalStateException(what + " read-only transaction-da icra oluna bilməz: "
                        + "@Transactional(readOnly = true) əvəzinə @Transactional istifadə edin.");
            }
        }
    }
}
