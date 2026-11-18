package io.github.dimkich.integration.testing.postgresql.repository.projection;

import lombok.Value;

/**
 * Raw {@code pg_type} row used to build a {@code PostgresTypeDescriptor}.
 */
@Value
public class PostgresTypeRow {
    int oid;
    String name;
    char kind;
    char category;
    int elementOid;
    int baseOid;
    int compositeOid;
    char delimiter;

    public boolean isDomain() {
        return kind == 'd' && baseOid != 0;
    }

    /**
     * Uses the same criteria as PostgreSQL's {@code IsTrueArrayType}: a base type in the array
     * category with a non-zero element OID. Geometric types such as {@code point} also have an
     * element OID (they support coordinate subscripting), but their category is {@code G}, so they
     * must stay scalars.
     */
    public boolean isArray() {
        return kind == 'b' && category == 'A' && elementOid != 0;
    }

    public boolean isComposite() {
        return compositeOid != 0;
    }
}
