package org.bdshka.sql.executors;

import java.util.Locale;
import java.util.regex.Pattern;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Column;
import org.bdshka.base.DbException;
import org.bdshka.base.SqlStatus;
import org.bdshka.storage.Schema;

final class SqlIdentifiers {

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z_0-9$]*");

    private SqlIdentifiers() {}

    static int columnPosition(Expression expression, Schema schema) {
        if (!(expression instanceof Column column) || column.getArrayConstructor() != null) {
            throw unsupported("Expected a simple column name");
        }
        return columnPosition(identifier(column.getFullyQualifiedName()), schema);
    }

    static int columnPosition(String name, Schema schema) {
        try {
            return schema.getColumnIndex(name);
        } catch (IllegalArgumentException e) {
            throw new DbException(SqlStatus.UNDEFINED_COLUMN, "Unknown column: " + name, e);
        }
    }

    static String identifier(String name) {
        return identifier(name, "Expected a simple unquoted identifier: " + name);
    }

    static String identifier(String name, String errorMessage) {
        if (!IDENTIFIER.matcher(name).matches()) {
            throw unsupported(errorMessage);
        }
        return normalize(name);
    }

    static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private static DbException unsupported(String message) {
        return new DbException(SqlStatus.FEATURE_NOT_SUPPORTED, message);
    }
}
