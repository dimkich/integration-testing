package io.github.dimkich.integration.testing.postgresql.config.container;

import com.playtika.testcontainer.common.properties.CommonContainerProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

/**
 * Settings of a PostgreSQL container started for one connection.
 * <p>
 * Common container settings (image, command, environment, startup timeout, reuse, pull policy,
 * labels, mounts and capabilities) are inherited from the Playtika
 * {@link CommonContainerProperties}. The connection starts a container by default, so this block
 * is optional: it only overrides the settings or disables the container with {@code enabled=false}
 * to use the external endpoint configured by the connection.
 * <p>
 * The defaults preserve the previous embedded PostgreSQL behaviour: image
 * {@code postgres:16-alpine}, user {@code postgresql}, password {@code letmein} and database
 * {@code test_db}.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PostgresContainerProperties extends CommonContainerProperties {

    /** Default Docker image: the image used by the previous embedded PostgreSQL. */
    public static final String DEFAULT_IMAGE = "postgres:16-alpine";

    /** Default PostgreSQL port inside the container. */
    public static final int DEFAULT_PORT = 5432;

    /** Default PostgreSQL user created by the container. */
    public static final String DEFAULT_USER = "postgresql";

    /** Default password of the PostgreSQL user. */
    public static final String DEFAULT_PASSWORD = "letmein";

    /** Default database created by the container. */
    public static final String DEFAULT_DATABASE = "test_db";

    /** Default readiness log regex of the official PostgreSQL image. */
    public static final String DEFAULT_WAIT_LOG_MESSAGE =
            ".*database system is ready to accept connections.*";

    /** Default number of readiness log lines: the init server and the final server. */
    public static final int DEFAULT_WAIT_LOG_TIMES = 2;

    /** PostgreSQL port inside the container; the default is used when not set. */
    private Integer port;

    /** User created by the container; the default is used when not set. */
    private String user;

    /** Password of the user created by the container; the default is used when not set. */
    private String password;

    /** Database created by the container; the default is used when not set. */
    private String database;

    /**
     * Classpath SQL file executed by the container after initialization, before the first
     * connection. The file is copied into {@code /docker-entrypoint-initdb.d}.
     */
    private String initScriptPath;

    /** Log readiness regex; overrides the default readiness check when set. */
    private String waitLogMessage;

    /** Number of log lines matching the readiness regex; 2 when not set. */
    private Integer waitLogTimes;

    @Override
    public String getDefaultDockerImage() {
        return DEFAULT_IMAGE;
    }

    /**
     * Returns the PostgreSQL port inside the container: the configured value wins over the
     * default.
     *
     * @return PostgreSQL port
     */
    public int resolvePort() {
        return port == null ? DEFAULT_PORT : port;
    }

    /**
     * Returns the user created by the container: the configured value wins over the default.
     *
     * @return PostgreSQL user
     */
    public String resolveUser() {
        return StringUtils.hasText(user) ? user : DEFAULT_USER;
    }

    /**
     * Returns the password of the user created by the container: the configured value wins over
     * the default.
     *
     * @return PostgreSQL password
     */
    public String resolvePassword() {
        return StringUtils.hasText(password) ? password : DEFAULT_PASSWORD;
    }

    /**
     * Returns the database created by the container: the configured value wins over the default.
     *
     * @return database name
     */
    public String resolveDatabase() {
        return StringUtils.hasText(database) ? database : DEFAULT_DATABASE;
    }

    /**
     * Returns whether an init script is configured.
     *
     * @return {@code true} when {@link #initScriptPath} is set
     */
    public boolean hasInitScript() {
        return StringUtils.hasText(initScriptPath);
    }

    /**
     * Returns the readiness log regex: the configured value wins over the default.
     *
     * @return readiness regex
     */
    public String resolveWaitLogMessage() {
        return StringUtils.hasText(waitLogMessage) ? waitLogMessage : DEFAULT_WAIT_LOG_MESSAGE;
    }

    /**
     * Returns how many log lines must match the readiness regex.
     *
     * @return required match count
     */
    public int resolveWaitLogTimes() {
        return waitLogTimes == null ? DEFAULT_WAIT_LOG_TIMES : waitLogTimes;
    }
}
