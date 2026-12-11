package org.bdshka.sql.executors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.update.Update;
import org.bdshka.base.DbException;
import org.bdshka.base.SqlStatus;
import org.bdshka.engine.QueryResult;
import org.bdshka.sql.ExpressionToJavaValueMapper;
import org.bdshka.sql.StatementExecutor;
import org.bdshka.storage.Record;
import org.bdshka.storage.RecordImpl;
import org.bdshka.storage.RowCursor;
import org.bdshka.storage.Schema;
import org.bdshka.storage.Storage;
import org.bdshka.storage.table.Column;
import org.bdshka.storage.table.ColumnValueConverter;
import org.bdshka.storage.table.Key;
import org.bdshka.storage.table.RowId;
import org.bdshka.storage.table.Table;

public final class UpdateExecutor implements StatementExecutor {

    private final Storage storage;

    public UpdateExecutor(Storage storage) {
        this.storage = storage;
    }

    @Override
    public boolean supports(Statement statement) {
        return statement instanceof Update;
    }

    @Override
    public QueryResult execute(Statement statement) {
        if (!(statement instanceof Update update)) {
            throw unsupported("Expected UPDATE");
        }
        String tableName = validate(update);
        Table table = storage.findTable(tableName)
                .orElseThrow(() -> new DbException(SqlStatus.UNDEFINED_TABLE, "Unknown table: " + tableName));
        Schema schema = table.getSchema();
        List<Assignment> assignments = assignments(update, schema);
        Predicate<Record> matches = WherePredicate.compile(update.getWhere(), schema);

        List<RowCursor.Entry> changes = new ArrayList<>();
        try (RowCursor cursor = table.scan()) {
            while (cursor.hasNext()) {
                RowCursor.Entry entry = cursor.next();
                if (!matches.test(entry.record())) {
                    continue;
                }
                Object[] values = entry.record().toArray();
                for (Assignment assignment : assignments) {
                    values[assignment.position()] = assignment.value();
                }
                changes.add(new RowCursor.Entry(entry.rowId(), new RecordImpl(schema, values)));
            }
        }

        if (changes.isEmpty()) {
            return new QueryResult.Command("UPDATE 0");
        }
        for (Assignment assignment : assignments) {
            validateAssignedValue(schema.getColumns().get(assignment.position()), assignment.value());
        }
        List<Integer> keyPositions = schema.getPrimaryKeyIndexes();
        if (assignments.stream().anyMatch(assignment -> keyPositions.contains(assignment.position()))) {
            validatePrimaryKeys(table, keyPositions, changes);
        }
        for (RowCursor.Entry change : changes) {
            table.update(change.rowId(), change.record());
        }
        return new QueryResult.Command("UPDATE " + changes.size());
    }

    private static String validate(Update update) {
        var target = update.getTable();
        if (target == null || target.getAlias() != null || target.getSampleClause() != null
                || target.getPivot() != null || target.getUnPivot() != null || target.getTimeTravel() != null
                || update.getFromItem() != null || update.getJoins() != null || update.getStartJoins() != null
                || update.getWithItemsList() != null) {
            throw unsupported("Expected UPDATE of a single table");
        }
        if (update.getReturningClause() != null || update.getOutputClause() != null
                || update.getOrderByElements() != null || update.getLimit() != null
                || update.getPreferringClause() != null || update.getOracleHint() != null
                || update.getModifierPriority() != null || update.isModifierIgnore()) {
            throw unsupported("Unsupported UPDATE option");
        }
        return SqlIdentifiers.identifier(target.getFullyQualifiedName());
    }

    private static List<Assignment> assignments(Update update, Schema schema) {
        var sets = update.getUpdateSets();
        if (sets == null || sets.isEmpty()) {
            throw new DbException(SqlStatus.SYNTAX_ERROR, "UPDATE requires at least one SET assignment");
        }

        List<Assignment> assignments = new ArrayList<>();
        Set<Integer> assigned = new HashSet<>();
        for (var set : sets) {
            var columns = set.getColumns();
            var values = set.getValues();
            if (columns.size() != 1 || values.size() != 1 || columns instanceof ParenthesedExpressionList<?>) {
                throw unsupported("Expected SET column = literal");
            }
            int position = SqlIdentifiers.columnPosition(set.getColumn(0), schema);
            Column column = schema.getColumns().get(position);
            if (!assigned.add(position)) {
                throw new DbException("42701", "Column specified twice: " + column.getName());
            }
            Object literal = ExpressionToJavaValueMapper.map(set.getValue(0));
            assignments.add(new Assignment(position, convertAssignment(column, literal)));
        }
        return assignments;
    }

    private static Object convertAssignment(Column column, Object literal) {
        try {
            return ColumnValueConverter.convert(column, literal);
        } catch (IllegalArgumentException e) {
            throw new DbException(SqlStatus.DATATYPE_MISMATCH, e.getMessage(), e);
        }
    }

    private static void validateAssignedValue(Column column, Object value) {
        if (value == null && (!column.isNullable() || column.isPrimaryKey())) {
            throw new DbException("23502", "Column " + column.getName() + " must not be null");
        }
        if (value instanceof String text && column.getMaxLength() > 0 && text.length() > column.getMaxLength()) {
            throw new DbException("22001", "Value for column " + column.getName() + " exceeds max length "
                    + column.getMaxLength());
        }
    }

    private static void validatePrimaryKeys(Table table, List<Integer> keyPositions, List<RowCursor.Entry> changes) {
        Set<Key> newKeys = new TreeSet<>();
        for (RowCursor.Entry change : changes) {
            Object[] components = keyPositions.stream().map(change.record()::get).toArray();
            Key key = Key.of(components);
            RowId existing = table.findRowId(key);
            if ((existing != null && !existing.equals(change.rowId())) || !newKeys.add(key)) {
                throw new DbException("23505", "Duplicate primary key: " + key);
            }
        }
    }

    private static DbException unsupported(String message) {
        return new DbException(SqlStatus.FEATURE_NOT_SUPPORTED, message);
    }

    private record Assignment(int position, Object value) {}
}
