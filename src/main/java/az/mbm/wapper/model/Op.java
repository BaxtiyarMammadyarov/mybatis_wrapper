package az.mbm.wapper.model;

/**
 * SQL operatorları - Ekvivalentlik, müqayisə və s. üçün
 * SQL Operators - For equality, comparison, and other operations
 */
public enum Op {
    EQUAL("="),
    NOT_EQUAL("!="),
    GREATER_THAN(">"),
    GREATER_THAN_OR_EQUAL(">="),
    LESS_THAN("<"),
    LESS_THAN_OR_EQUAL("<="),
    IN("IN"),
    NOT_IN("NOT IN"),
    LIKE("LIKE"),
    NOT_LIKE("NOT LIKE"),
    BETWEEN("BETWEEN"),
    IS_NULL("IS NULL"),
    IS_NOT_NULL("IS NOT NULL");

    private final String operator;

    Op(String operator) {
        this.operator = operator;
    }

    public String getOperator() {
        return operator;
    }
}
