# Compatibility tests

`integration-testing-compatibility` is a standalone Maven reactor that runs the library test
sources against the installed library artifact on every supported Spring Boot line:
`boot-3.0` … `boot-4.2`, with seven cells per line (`core`, `postgresql`, `redis`, `kafka`,
`s3`, `zookeeper`, `web`). The library is never recompiled, so the matrix checks the exact
artifact users get. Per-line ZooKeeper, Testcontainers and Surefire overrides live in the line
POMs; Boot 4 lines also need JUnit 6. Spring Cloud is not part of the matrix: the library does
not use bootstrap.

The S3 cells start real MinIO and LocalStack containers and therefore need Docker. The S3 module tests exercise
the YAML serde, so the cell declares `jackson-dataformat-yaml` explicitly: the module's own copy
is test-scoped and is not transitive. Boot 4 defaults to Jackson 3, but still manages Jackson 2
through its Jackson 2 BOM, so the same cell POM works on every line.

## Non-Boot-managed versions

Spring Boot does not manage these libraries, so each line pins the version a project on that
Boot release would use:

| Line       | Spring Boot | ZooKeeper | Redisson      | BouncyCastle | DBUnit |
|------------|-------------|-----------|---------------|--------------|--------|
| `boot-3.0` | 3.0.13      | 3.6.4     | 3.21.3 / sd30 | 1.77         | 3.0.0  |
| `boot-3.1` | 3.1.12      | 3.7.2     | 3.24.3 / sd31 | 1.78.1       | 3.0.0  |
| `boot-3.2` | 3.2.12      | 3.8.4     | 3.30.0 / sd32 | 1.79         | 3.0.0  |
| `boot-3.3` | 3.3.13      | 3.9.2     | 3.39.0 / sd33 | 1.81         | 3.0.0  |
| `boot-3.4` | 3.4.13      | 3.9.3     | 3.47.0 / sd34 | 1.83         | 3.0.0  |
| `boot-3.5` | 3.5.16      | 3.9.3     | 3.52.0 / sd35 | 1.84         | 3.2.0  |
| `boot-4.0` | 4.0.10      | 3.9.4     | 4.5.0 / sd40  | 1.87         | 3.5.3  |
| `boot-4.1` | 4.1.3       | 3.9.5     | 4.8.0 / sd41  | 1.87         | 3.5.3  |
| `boot-4.2` | 4.2.0       | 3.9.7     | 4.8.0 / sd41  | 1.87         | 3.5.3  |

- Redisson follows the line's Spring Data generation (`redisson-spring-data-XX`); `boot-4.2`
  uses the 4.1 generation because `redisson-spring-data-42` does not exist yet.
- DBUnit cannot go below 3.0.0: the installed artifact uses `XmlWriter(OutputStream, Charset)`
  and `XmlWriter(Writer, Charset)`, which 2.x lacks.
- `bcprov`, `bcutil` and `bcpkix` are always pinned to the same version.
- ZooKeeper is not managed by Spring Boot either. The library POM declares 3.9.7, so without
  an override every line would resolve the same client. The first three lines pin the last
  patch of the 3.6/3.7/3.8 branches (3.6.4, 3.7.2, 3.8.4), so the matrix covers the minimum
  supported 3.6 branch as well as 3.7 and 3.8. The remaining lines follow the 3.9 patch
  chronology and finish at the library's own 3.9.7. Batched reads and persistent watches
  require ZooKeeper 3.6+. The container image stays 3.9.7 in every cell, so older clients are
  tested against a newer server. All 290 tests pass on each pinned version.

## Version

The harness version and the library artifact under test share the `revision` property:
`integration-testing.version` defaults to `${revision}`. When the library version changes,
update `<revision>` in this POM together with the one in the library root; the 63 parent
references in the line and cell POMs stay as `${revision}`. To run the matrix against another
published artifact, pass `-Dintegration-testing.version=...`.

## Running

```cmd
mvn -DskipTests install
mvn -f integration-testing-compatibility/pom.xml -T 7 -fae test
```

A full run takes about 25 minutes on a 20-CPU Docker Desktop and must end with 0 failures.
With seven cells per line, `-T 7` runs a whole line at once; if a container cell flakes under
load, rerun that cell individually. A single cell:

```cmd
mvn -f integration-testing-compatibility/pom.xml -pl boot-3.0/boot-3.0-core test
```

## Docker

Default Docker address pools allow about 31 networks, which the matrix exhausts. Raise them in
`%USERPROFILE%\.docker\daemon.json` while Docker Desktop is stopped (it rewrites the file on
start):

```json
{
  "default-address-pools": [
    { "base": "172.30.0.0/16", "size": 24 },
    { "base": "172.31.0.0/16", "size": 24 }
  ]
}
```

After an aborted run, remove stale networks with `docker network prune -f`.

## JDK

Boot 3.0 tests run on JDK 17 via a Maven toolchain: add the JDK to
`%USERPROFILE%\.m2\toolchains.xml`. Other lines use the JDK that runs Maven.
