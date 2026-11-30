package traci;

import de.tudresden.sumo.util.SumoCommand;
import it.polito.appeal.traci.SumoTraciConnection;

import java.io.IOException;
import java.util.Map;

/**
 * {@link TraciConnection} backed by the real TraaS client.
 */
public class SumoTraciAdapter implements TraciConnection {

    private final SumoTraciConnection conn;

    public SumoTraciAdapter(SumoTraciConnection conn) {
        this.conn = conn;
    }

    /**
     * Starts a SUMO process for the given configuration and connects to it.
     * @param sumoBinary name or path of the SUMO executable (e.g. "sumo")
     * @param configFile path to the .sumocfg file
     * @param options additional SUMO command line options (without leading dashes)
     */
    public static SumoTraciAdapter start(String sumoBinary, String configFile, Map<String, String> options) throws IOException {
        SumoTraciConnection conn = new SumoTraciConnection(sumoBinary, configFile);
        options.forEach(conn::addOption);
        conn.runServer();
        return new SumoTraciAdapter(conn);
    }

    @Override
    public Object do_job_get(SumoCommand cmd) throws Exception {
        return conn.do_job_get(cmd);
    }

    @Override
    public void do_job_set(SumoCommand cmd) throws Exception {
        conn.do_job_set(cmd);
    }

    @Override
    public void do_timestep() throws Exception {
        conn.do_timestep();
    }

    @Override
    public void close() {
        conn.close();
    }

    @Override
    public boolean isClosed() {
        return conn.isClosed();
    }
}
