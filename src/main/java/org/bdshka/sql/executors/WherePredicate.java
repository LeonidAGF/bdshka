package org.bdshka.sql.executors;

import java.math.BigDecimal;
import java.util.function.Predicate;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import org.bdshka.base.DbException;
import org.bdshka.base.SqlStatus;
import org.bdshka.sql.ExpressionToJavaValueMapper;
import org.bdshka.storage.Record;
import org.bdshka.storage.Schema;
import org.bdshka.storage.table.ColumnType;
import org.bdshka.storage.table.ColumnValueConverter;

final class WherePredicate {

    private WherePredicate() {}

    static Predicate<Record> compile(Expression where, Schema schema) {
        if (where == null) {
            return record -> true;
        }
        EqualsTo equals = validate(where);
        int position = SqlIdentifiers.columnPosition(equals.getLeftExpression(), schema);
        var column = schema.getColumns().get(position);
        Object literal = ExpressionToJavaValueMapper.map(equals.getRightExpression());
        if (literal == null) {
            return record -> false;
        }
        try {
            ColumnType type = column.getType();
            if (literal instanceof Number && (type == ColumnType.SMALLINT || type == ColumnType.INT || type == ColumnType.BIGINT)) {
                BigDecimal expected = new BigDecimal(literal.toString());
                return record -> equalValues(record.get(position), expected);
            }
            Object expected = ColumnValueConverter.convert(column, literal);
            if (type == ColumnType.CHAR) {
                String text = trimPadding((String) expected);
                return record -> record.get(position) instanceof String value && text.equals(trimPadding(value));
            }
            return record -> equalValues(record.get(position), expected);
        } catch (IllegalArgumentException e) {
            throw new DbException(SqlStatus.DATATYPE_MISMATCH, e.getMessage(), e);
        }
    }

    private static EqualsTo validate(Expression where) {
        if (!(where instanceof EqualsTo equals) || equals.getOldOracleJoinSyntax() != 0 || equals.getOraclePriorPosition() != 0) {
            throw unsupported("Expected WHERE column = literal");
        }
        return equals;
    }

    private static boolean equalValues(Object value, Object expected) {
        if (value == null) {
            return false;
        }
        if (expected instanceof BigDecimal decimal) {
            BigDecimal actual = value instanceof BigDecimal number ? number : BigDecimal.valueOf(((Number) value).longValue());
            return decimal.compareTo(actual) == 0;
        }
        if (expected instanceof Float || expected instanceof Double) {
            return ((Number) value).doubleValue() == ((Number) expected).doubleValue() || value.equals(expected);
        }
        return expected.equals(value);
    }

    private static String trimPadding(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == ' ') {
            end--;
        }
        return value.substring(0, end);
    }

    private static DbException unsupported(String message) {
        return new DbException(SqlStatus.FEATURE_NOT_SUPPORTED, message);
    }
}
