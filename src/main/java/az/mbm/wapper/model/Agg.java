package az.mbm.wapper.model;

/**
 * SQL Aggregation Funksiyaları
 * SQL Aggregation Functions
 */
public enum Agg {
    SUM("SUM"),
    AVG("AVG"),
    COUNT("COUNT"),
    MAX("MAX"),
    MIN("MIN");

    private final String function;

    Agg(String function) {
        this.function = function;
    }

    public String getFunction() {
        return function;
    }
}
