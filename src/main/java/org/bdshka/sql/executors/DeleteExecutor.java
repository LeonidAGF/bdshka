package org.bdshka.sql.executors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.delete.Delete;
import org.bdshka.base.DbException;
import org.bdshka.base.SqlStatus;
import org.bdshka.engine.QueryResult;
import org.bdshka.sql.StatementExecutor;
import org.bdshka.storage.Record;
import org.bdshka.storage.RowCursor;
import org.bdshka.storage.Storage;
import org.bdshka.storage.table.RowId;
import org.bdshka.storage.table.Table;

public final class DeleteExecutor implements StatementExecutor {

    private final Storage storage;

    public DeleteExecutor(Storage storage) {
        this.storage = storage;
    }

    @Override
    public boolean supports(Statement statement) {
        return statement instanceof Delete;
    }

    @Override
    public QueryResult execute(Statement statement) {
        if (!(statement instanceof Delete delete)) {
            throw unsupported("Expected DELETE");
        }
        String tableName = validate(delete);
        Table table = storage.findTable(tableName)
                .orElseThrow(() -> new DbException(SqlStatus.UNDEFINED_TABLE, "Unknown table: " + tableName));
        Predicate<Record> matches = WherePredicate.compile(delete.getWhere(), table.getSchema());

        List<RowId> rowsToDelete = new ArrayList<>();
        try (RowCursor cursor = table.scan()) {
            while (cursor.hasNext()) {
                RowCursor.Entry entry = cursor.next();
                if (matches.test(entry.record())) {
                    rowsToDelete.add(entry.rowId());
                }
            }
        }
        for (RowId rowId : rowsToDelete) {
            table.delete(rowId);
        }
        return new QueryResult.Command("DELETE " + rowsToDelete.size());
    }

    private static String validate(Delete delete) {
        var target = delete.getTable();
        if (target == null || !delete.isHasFrom() || target.getAlias() != null || target.getSampleClause() != null
                || target.getPivot() != null || target.getUnPivot() != null || target.getTimeTravel() != null
                || hasItems(delete.getTables()) || hasItems(delete.getUsingFromItemList())
                || hasItems(delete.getJoins()) || hasItems(delete.getWithItemsList())) {
            throw unsupported("Expected DELETE FROM a single table");
        }
        if (delete.getReturningClause() != null || delete.getOutputClause() != null
                || hasItems(delete.getOrderByElements()) || delete.getLimit() != null
                || delete.getPreferringClause() != null || delete.getOracleHint() != null
                || delete.getModifierPriority() != null || delete.isModifierIgnore() || delete.isModifierQuick()) {
            throw unsupported("Unsupported DELETE option");
        }
        return SqlIdentifiers.identifier(target.getFullyQualifiedName());
    }

    private static boolean hasItems(List<?> items) {
        return items != null && !items.isEmpty();
    }

    private static DbException unsupported(String message) {
        return new DbException(SqlStatus.FEATURE_NOT_SUPPORTED, message);
    }
}
