package io.github.dimkich.integration.testing.dbunit;

import org.dbunit.database.DatabaseConfig;
import org.dbunit.database.IDatabaseConnection;
import org.dbunit.database.statement.IBatchStatement;
import org.dbunit.database.statement.IStatementFactory;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.xml.FlatXmlDataSetBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.SAXParseException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DbUnitOperationsTest {
    private final IDataSet dataSet = mock(IDataSet.class);
    private final IDatabaseConnection connection = mock(IDatabaseConnection.class);
    private final IStatementFactory statementFactory = mock(IStatementFactory.class);
    private final IBatchStatement statement = mock(IBatchStatement.class);

    @Test
    void deleteFromTableBatchesQualifiedNames() throws Exception {
        prepareConnection();

        new DeleteFromTableOperation().execute(connection, dataSet);

        verify(statement).addBatch("delete from public.users");
        verify(statement).addBatch("delete from public.orders");
        verify(statement).executeBatch();
    }

    @Test
    void truncateCascadeBatchesQualifiedNames() throws Exception {
        prepareConnection();

        new TruncateCascadeTableOperation().execute(connection, dataSet);

        verify(statement).addBatch("truncate table public.users cascade");
        verify(statement).addBatch("truncate table public.orders cascade");
        verify(statement).executeBatch();
    }

    @Test
    void writerRendersRowsAndNullColumns() throws Exception {
        IDataSet source = new FlatXmlDataSetBuilder().build(new StringReader("""
                <dataset>
                    <users id="1" name="Ivan"/>
                    <users id="2"/>
                </dataset>
                """));

        StringWriter out = new StringWriter();
        new HumanReadableXmlWriter(out).write(source);

        assertThat(out.toString())
                .contains("<dataset>", "<users>", "<id>1</id>", "<name>Ivan</name>",
                        "<id>2</id>", "null=\"true\"");
    }

    @Test
    void writerConstructorsAndPrettyPrintSwitch() throws Exception {
        IDataSet source = new FlatXmlDataSetBuilder().build(new StringReader("""
                <dataset><users id="1" name="Ivan"/></dataset>
                """));

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        new HumanReadableXmlWriter(stream).write(source);
        assertThat(stream.toString(StandardCharsets.UTF_8)).contains("<users>");

        ByteArrayOutputStream charsetStream = new ByteArrayOutputStream();
        new HumanReadableXmlWriter(charsetStream, StandardCharsets.UTF_8).write(source);
        assertThat(charsetStream.toString(StandardCharsets.UTF_8)).contains("<users>");

        StringWriter writerOut = new StringWriter();
        new HumanReadableXmlWriter(writerOut, StandardCharsets.UTF_8).write(source);
        assertThat(writerOut.toString()).contains("<users>");

        StringWriter plainOut = new StringWriter();
        HumanReadableXmlWriter writer = new HumanReadableXmlWriter(plainOut);
        writer.setPrettyPrint(false);
        writer.write(source);
        assertThat(plainOut.toString()).contains("<users>").doesNotContain("\n");
    }

    @Test
    void writerWrapsIoException() throws Exception {
        IDataSet source = new FlatXmlDataSetBuilder().build(new StringReader("<dataset/>"));

        assertThatThrownBy(() -> new HumanReadableXmlWriter(new FailingWriter()).write(source))
                .isInstanceOf(DataSetException.class);
    }

    @Test
    void humanXmlRejectsExternalEntity(@TempDir Path dir) throws Exception {
        Path secret = dir.resolve("secret.txt");
        Files.writeString(secret, "secret-content");
        String xml = "<!DOCTYPE dataset [<!ENTITY xxe SYSTEM \"" + secret.toUri()
                + "\">]><dataset><users><id>&xxe;</id></users></dataset>";

        assertThatThrownBy(() -> new HumanReadableXmlDataSet(new ByteArrayInputStream(xml.getBytes())))
                .isInstanceOf(SAXParseException.class)
                .hasMessageContaining("DOCTYPE is disallowed");
    }

    private void prepareConnection() throws Exception {
        DatabaseConfig config = new DatabaseConfig();
        config.setProperty(DatabaseConfig.PROPERTY_STATEMENT_FACTORY, statementFactory);
        when(connection.getConfig()).thenReturn(config);
        when(connection.getSchema()).thenReturn("public");
        when(statementFactory.createBatchStatement(connection)).thenReturn(statement);
        when(dataSet.getTableNames()).thenReturn(new String[]{"users", "orders"});
    }

    private static class FailingWriter extends Writer {
        @Override
        @SuppressWarnings("NullableProblems")
        public void write(char[] cbuf, int off, int len) throws IOException {
            throw new IOException("failed on purpose");
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }
}
