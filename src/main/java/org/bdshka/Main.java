package org.bdshka;

import org.bdshka.engine.SqlEngine;
import org.bdshka.engine.SqlEngineImpl;
import org.bdshka.server.Server;
import org.bdshka.server.auth.AuthMethod;

import static org.bdshka.Constants.PORT;

public class Main {
    /**
     * app start point
     * @throws Exception
     */
    public static void main(String[] args) throws Exception {
        SqlEngine engine = new SqlEngineImpl();
        Server server = new Server(PORT, engine);
        server.start();
    }
}
