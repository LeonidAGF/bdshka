package org.bdshka.sql;

import java.util.List;
import net.sf.jsqlparser.statement.Statement;

public interface SqlParser {
    List<Statement> parse(String sql);
}