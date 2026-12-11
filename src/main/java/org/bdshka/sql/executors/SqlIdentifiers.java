package org.bdshka.sql.executors;

import java.util.Locale;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Column;
import org.bdshka.base.DbException;
import org.bdshka.base.SqlStatus;
import org.bdshka.storage.Schema;

final class SqlIdentifiers {

    private SqlIdentifiers() {}

    static int columnPosition(Expression expression, Schema schema) {
        if (!(expression instanceof Column column) || column.getArrayConstructor() != null) {
            throw unsupported("Expected a simple column name");
        }
        String name = identifier(column.getFullyQualifiedName());
        try {
            return schema.getColumnIndex(name);
        } catch (IllegalArgumentException e) {
            throw new DbException(SqlStatus.UNDEFINED_COLUMN, "Unknown column: " + name, e);
        }
    }

    static String identifier(String name) {
        if (!name.matches("[A-Za-z_][A-Za-z_0-9$]*")) {
            throw unsupported("Expected a simple unquoted identifier: " + name);
        }
        return name.toLowerCase(Locale.ROOT);
    }

    private static DbException unsupported(String message) {
        return new DbException(SqlStatus.FEATURE_NOT_SUPPORTED, message);
    }
}
