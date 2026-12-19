package io.github.dimkich.integration.testing.format.common.serializer;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;

import java.io.IOException;
import java.net.InetAddress;

public class InetAddressDeserializer extends StdScalarDeserializer<InetAddress> {
    public InetAddressDeserializer() {
        super(InetAddress.class);
    }

    @Override
    public InetAddress deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        String value = parser.getValueAsString();
        int slash = value.lastIndexOf('/');
        if (slash < 0) {
            return InetAddress.getByName(value);
        }
        InetAddress address = InetAddress.getByName(value.substring(slash + 1));
        return InetAddress.getByAddress(value.substring(0, slash), address.getAddress());
    }
}
