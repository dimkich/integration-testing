package io.github.dimkich.integration.testing.postgresql.dbunit;

import java.sql.Types;

/**
 * DBUnit data type of the PostgreSQL geometric types. The fixture value is the standard textual
 * literal (for example {@code (3,4)} for a point) and is bound as a typed {@link org.postgresql.util.PGobject},
 * so PostgreSQL parses the literal into the column type itself.
 */
public class GeometryDataType extends PgObjectDataType {

    public GeometryDataType(String pgType) {
        super(pgType, Types.OTHER);
    }
}
