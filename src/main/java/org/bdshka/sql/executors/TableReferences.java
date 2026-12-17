package org.bdshka.sql.executors;

import net.sf.jsqlparser.schema.Table;

final class TableReferences {

    private TableReferences() {}

    static boolean hasAliasOrModifiers(Table table) {
        return table.getAlias() != null || table.getSampleClause() != null
                || table.getPivot() != null || table.getUnPivot() != null || table.getTimeTravel() != null;
    }
}
