package az.mbm.wapper.core;

/**
 * Sorğu nəticəsinin DTO-ya çevrilməsi mümkün olmadıqda: DTO sinfinin parametrsiz konstruktoru yoxdur,
 * dəyər sahənin tipinə çevrilə bilmir (məs. "abc" -> Long), skalyar tipə çox sütunlu sətir verilib və s.
 *
 * <p>Bu, sorğunun yox, kodun (DTO-nun) səhvidir; ona görə {@link InvalidQueryException} kimi 400-ə yox,
 * 500-ə uyğundur.
 */
public class DtoMappingException extends IllegalStateException {

    public DtoMappingException(String message) {
        super(message);
    }

    public DtoMappingException(String message, Throwable cause) {
        super(message, cause);
    }
}
