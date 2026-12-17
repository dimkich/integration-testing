package io.github.dimkich.integration.testing.initialization.sql;

import io.github.dimkich.integration.testing.dbunit.DatasetPath;
import io.github.dimkich.integration.testing.initialization.TestInitState;
import io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Getter
@ToString
@NoArgsConstructor
public class SqlStorageSetupState implements TestInitState<SqlStorageSetupState> {
    private final Map<SQLDataStorageService, InitData> initData = new LinkedHashMap<>();

    SqlStorageSetupState(SQLDataStorageService storage, InitData initData) {
        this.initData.put(storage, initData);
    }

    @Override
    public SqlStorageSetupState merge(SqlStorageSetupState state) {
        initData.putAll(state.initData);
        return this;
    }

    @Override
    public SqlStorageSetupState copy() {
        SqlStorageSetupState copy = new SqlStorageSetupState();
        copy.initData.putAll(this.initData);
        return copy;
    }

    InitData getInitData(SQLDataStorageService service) {
        return initData.get(service);
    }

    @Data
    static class InitData {
        private List<String> sql = new ArrayList<>();
        private Set<DatasetPath> datasets = new LinkedHashSet<>();
    }
}
