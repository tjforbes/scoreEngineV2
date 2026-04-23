package ca.islandhealth.cldscoringv2.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "connections.chrt-dist-tracking-proto")
public class ChrtConnectionProperties {
    private String jdbcUrl;
    private String username;
    private String passwordEnv;
    private Pool pool = new Pool();

    public static class Pool {
        private int maximumPoolSize = 4;
        private int minimumIdle = 0;

        public int getMaximumPoolSize() { return maximumPoolSize; }
        public void setMaximumPoolSize(int maximumPoolSize) { this.maximumPoolSize = maximumPoolSize; }
        public int getMinimumIdle() { return minimumIdle; }
        public void setMinimumIdle(int minimumIdle) { this.minimumIdle = minimumIdle; }
    }

    public String getJdbcUrl() { return jdbcUrl; }
    public void setJdbcUrl(String jdbcUrl) { this.jdbcUrl = jdbcUrl; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPasswordEnv() { return passwordEnv; }
    public void setPasswordEnv(String passwordEnv) { this.passwordEnv = passwordEnv; }
    public Pool getPool() { return pool; }
    public void setPool(Pool pool) { this.pool = pool; }
}
