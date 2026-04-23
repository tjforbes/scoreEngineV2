package ca.islandhealth.cldscoringv2.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

@Configuration
@EnableConfigurationProperties({
        ChrtConnectionProperties.class,
        ExclConnectionProperties.class,
        V2ScoringProperties.class
})
public class AppWiringConfig {

    @Bean(name = "chrtDataSource")
    public DataSource chrtDataSource(ChrtConnectionProperties c) {
        String pwd = (c.getPasswordEnv() == null || c.getPasswordEnv().isBlank()) ? null : System.getenv(c.getPasswordEnv());
        HikariConfig hc = new HikariConfig();
        hc.setDriverClassName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
        hc.setJdbcUrl(c.getJdbcUrl());
        hc.setUsername(c.getUsername());
        hc.setPassword(pwd);
        hc.setMaximumPoolSize(c.getPool().getMaximumPoolSize());
        hc.setMinimumIdle(c.getPool().getMinimumIdle());
        hc.setPoolName("cld-chrt");
        hc.setAutoCommit(true);
        hc.addDataSourceProperty("encrypt", "true");
        hc.addDataSourceProperty("trustServerCertificate", "true");
        return new HikariDataSource(hc);
    }

    @Bean(name = "exclDataSource")
    public DataSource exclDataSource(ExclConnectionProperties c) {
        String pwd = (c.getPasswordEnv() == null || c.getPasswordEnv().isBlank()) ? null : System.getenv(c.getPasswordEnv());
        HikariConfig hc = new HikariConfig();
        hc.setDriverClassName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
        hc.setJdbcUrl(c.getJdbcUrl());
        hc.setUsername(c.getUsername());
        hc.setPassword(pwd);
        hc.setMaximumPoolSize(c.getPool().getMaximumPoolSize());
        hc.setMinimumIdle(c.getPool().getMinimumIdle());
        hc.setPoolName("cld-excl");
        hc.setAutoCommit(true);
        hc.addDataSourceProperty("encrypt", "true");
        hc.addDataSourceProperty("trustServerCertificate", "true");
        return new HikariDataSource(hc);
    }

    @Bean
    @Qualifier("chrtJdbc")
    public JdbcTemplate chrtJdbc(@Qualifier("chrtDataSource") DataSource ds) {
        return new JdbcTemplate(ds);
    }

    @Bean
    @Qualifier("exclJdbc")
    public JdbcTemplate exclJdbc(@Qualifier("exclDataSource") DataSource ds) {
        return new JdbcTemplate(ds);
    }
}
