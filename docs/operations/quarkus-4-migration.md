# Quarkus 4 migration plan

## Target

Target the Quarkus **4.0.2** platform release for the first CRM 4.x migration pass (released 10 December 2026). Re-evaluate the target before merge if a newer supported 4.0 maintenance release is available.

Official references:
- https://quarkus.io/blog/quarkus-4-0-released/
- https://quarkus.io/blog/quarkus-4-0-2-released/
- https://quarkus.io/guides/migration-guide-4-0

## Verified CRM build topology

- CRM is a three-module Maven reactor: domain, application, adapter.
- The CRM root POM inherits `tech.kayys.numou:numou-framework:0.1.0-SNAPSHOT` using `../core/framework/pom.xml`.
- The adapter declares `quarkus-maven-plugin` with `${quarkus.platform.version}`; it does not own a Quarkus version.
- Quarkus extension dependencies are versionless and therefore rely on dependency management inherited from the shared framework parent/BOM.
- The referenced parent path is outside this repository. Its source and current managed Quarkus version were not available from this repository snapshot.

**Consequent rule:** do not add a CRM-local Quarkus BOM or plugin version. That would split platform alignment and can produce mixed Quarkus artifacts across Numou modules. The shared framework parent/BOM must move to Quarkus 4 as the coordinated platform change.

## Required platform changes

1. Update the shared framework's Quarkus platform BOM and `quarkus-maven-plugin` together to 4.0.2 (or the approved current 4.0 patch).
2. Set the shared Java toolchain/release baseline to Java 21 or newer. Quarkus 4 no longer supports Java 17.
3. Run the Quarkus 4 update tooling against the platform parent and CRM adapter; review every generated change rather than accepting it blindly.
4. Align Jackson 3 across the platform. Audit imports, serializers, custom modules, REST payloads, and any direct Jackson dependencies.
5. Validate Hibernate ORM 8 / Hibernate Reactive and Jakarta Persistence 4 compatibility, especially Panache, mappings, custom converters, and reactive transaction boundaries.
6. Audit direct Vert.x APIs and reactive PostgreSQL client usage for Vert.x 5 changes.
7. Recheck all Quarkus extensions and third-party integrations for Quarkus 4 compatibility; do not assume every Quarkiverse extension is ready.
8. Re-run native-image, container, migration, tenant-isolation, and end-to-end tests on the supported JDK.

## CRM-specific compatibility inventory

| Area | Current CRM use | Migration verification |
|---|---|---|
| REST | `quarkus-rest`, `quarkus-rest-jackson` | REST 4 and Jackson 3 serialization/deserialization |
| CDI | `quarkus-arc`, CDI annotations and build-property gating | CDI 5 bean discovery, qualifiers, producer and conditional-bean behavior |
| Persistence | Hibernate Reactive Panache and PostgreSQL reactive client | Hibernate Reactive / ORM 8 and Vert.x 5 behavior |
| JDBC migrations | `quarkus-jdbc-postgresql`, `quarkus-flyway` | Flyway startup and schema migration against supported PostgreSQL |
| Validation | `quarkus-hibernate-validator` | Jakarta Validation integration and constraint behavior |
| OpenAPI | `quarkus-smallrye-openapi` | Extension availability and generated schema compatibility |
| Tests | JUnit 5 and adapter tests | JDK 21 CI, Quarkus test lifecycle and integration test execution |

## Merge gates

- Shared parent/BOM change is merged or available on the CRM validation branch.
- Effective POM confirms one Quarkus 4 platform version for every Quarkus artifact and plugin.
- Maven reactor compiles on JDK 21+ with no mixed Quarkus 3/4 dependency tree.
- Unit, persistence, REST, tenant-isolation, Flyway, and integration tests pass.
- API contract snapshots and representative serialized payloads are reviewed for Jackson 3 changes.
- Runtime smoke test passes in JVM mode; native mode is verified if it is a supported deployment target.
- Upgrade and rollback procedures are documented.

## Current status

This CRM repository can prepare and audit its module-specific compatibility, but the actual platform version is inherited from a parent POM outside this repository. This change therefore records the verified migration contract and gates; it intentionally does **not** claim that CRM has already been upgraded to Quarkus 4. The coordinated parent/BOM change is a prerequisite for the executable migration.
