# Compatibility tests

`integration-testing-compatibility` is a standalone Maven reactor that runs the library test
sources against the installed `0.4.0` artifact on every supported Spring Boot line. A line is a
directory (`boot-3.0` … `boot-4.2`) with five cells (`core`, `postgresql`, `redis`, `kafka`,
`web`). The library main code is never recompiled, so the matrix checks the exact artifact users
get.

The `boot-4.0` line runs on Spring Boot 4.0, Spring Cloud 2025.1 and Playtika Testcontainers 4.0.
The `boot-4.1` line runs on Spring Boot 4.1, the same Spring Cloud 2025.1 line and Playtika
Testcontainers 4.1. The `boot-4.2` line runs on Spring Boot 4.2, Spring Cloud 2026.0 and Playtika
Testcontainers 4.1. Boot 4 ships JUnit 6, so all three lines override Surefire to 3.5.6. They also
pin BouncyCastle to 1.78.1: otherwise the test classpath mixes a newer `bcprov` with the `bcpkix`
pulled by the installed web artifact.

Each leaf directory is named after its artifact: `boot-3.0/boot-3.0-core` has the artifact ID
`boot-3.0-core`, and the line parent is `boot-3.0`.

## Running the matrix

Run `install` first so the harness picks up the current local artifact, then run the matrix:

```cmd
mvn -DskipTests install
mvn -f integration-testing-compatibility/pom.xml -T 10 -fae test
```

`-T 10` is the recommended level of parallelism; `-T 20` also passes and is only marginally
faster because the container-heavy cells dominate. A full run is about 8–10 minutes on a 20-CPU
Docker Desktop and must end with 0 failures.

## Docker address pools

Docker's default address pools allow only about 31 networks, which the matrix exhausts at high
parallelism. Increase them in `%USERPROFILE%\.docker\daemon.json`, merging with the existing
contents, and restart Docker Desktop:

```json
{
  "default-address-pools": [
    { "base": "172.30.0.0/16", "size": 24 },
    { "base": "172.31.0.0/16", "size": 24 }
  ]
}
```

This gives 512 networks. Docker Desktop must be stopped while `daemon.json` is edited: when it
starts, it rewrites the file from its cached settings.

After an aborted run, remove stale Testcontainers networks with `docker network prune -f`.

## One cell

```cmd
mvn -f integration-testing-compatibility/boot-3.0/boot-3.0-core/pom.xml test
```

## JDK toolchain for Boot 3.0

Boot 3.0 runs its tests on JDK 17 through a Maven toolchain, so the JDK must be listed in
`%USERPROFILE%\.m2\toolchains.xml`:

```xml
<toolchains>
    <toolchain>
        <type>jdk</type>
        <provides><version>17.0.9</version></provides>
        <configuration>
            <jdkHome>C:\Program Files\Amazon Corretto\jdk17.0.9_8</jdkHome>
        </configuration>
    </toolchain>
</toolchains>
```

The other lines run on the JDK that runs Maven.
