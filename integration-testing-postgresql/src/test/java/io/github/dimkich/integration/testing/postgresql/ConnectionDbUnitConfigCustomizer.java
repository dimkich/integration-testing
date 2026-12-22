package io.github.dimkich.integration.testing.postgresql;

import io.github.dimkich.integration.testing.dbunit.DbUnitConfigCustomizer;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
abstract class ConnectionDbUnitConfigCustomizer implements DbUnitConfigCustomizer {
    private final String connectionName;

    @Override
    public final boolean supports(String connectionName) {
        return this.connectionName.equals(connectionName);
    }
}
