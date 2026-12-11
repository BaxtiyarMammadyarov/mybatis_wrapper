package az.mbm.wapper.core;

/**
 * İstifadəçidən (frontend-dən) gələn yanlış sorğu parametri: naməlum sıralama sahəsi, yanlış istiqamət və s.
 * Spring-də @RestControllerAdvice ilə 400 Bad Request-ə çevirmək tövsiyə olunur.
 */
public class InvalidQueryException extends IllegalArgumentException {
    public InvalidQueryException(String message) {
        super(message);
    }
}
