package az.mbm.wapper.model;

/**
 * Riyazi Operatorları - Hesablanmış Sütunlar üçün
 * Math Operators - For computed columns
 */
public enum MathOp {
    MULTIPLY("*"),
    DIVIDE("/"),
    ADD("+"),
    SUBTRACT("-");

    private final String operator;

    MathOp(String operator) {
        this.operator = operator;
    }

    public String getOperator() {
        return operator;
    }
}
