package io.github.dimkich.integration.testing.format;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.databind.util.TokenBuffer;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import com.fasterxml.jackson.dataformat.xml.ser.ToXmlGenerator;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.TestCase;
import io.github.dimkich.integration.testing.TestContainer;
import io.github.dimkich.integration.testing.TestPart;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.date.time.DateTimeConfig;
import io.github.dimkich.integration.testing.date.time.PeriodDuration;
import io.github.dimkich.integration.testing.execution.StubCall;
import io.github.dimkich.integration.testing.execution.TestHook;
import io.github.dimkich.integration.testing.format.common.map.LinkedHashMapObjectObject;
import io.github.dimkich.integration.testing.format.common.map.LinkedHashMapStringObject;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringObject;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import io.github.dimkich.integration.testing.format.common.type.synthetic.SyntheticGenericArrayType;
import io.github.dimkich.integration.testing.format.common.type.synthetic.SyntheticParameterizedType;
import io.github.dimkich.integration.testing.format.common.type.synthetic.SyntheticWildcardType;
import io.github.dimkich.integration.testing.format.dto.*;
import io.github.dimkich.integration.testing.format.dto.map.*;
import io.github.dimkich.integration.testing.format.xml.XmlConfig;
import io.github.dimkich.integration.testing.format.xml.XmlTestMapper;
import io.github.dimkich.integration.testing.initialization.TestInit;
import io.github.dimkich.integration.testing.initialization.bean.property.BeanPropertyInit;
import io.github.dimkich.integration.testing.message.AbstractMessage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;

import java.io.IOException;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.SecureRandom;
import java.time.ZoneId;
import java.util.*;

import static io.github.dimkich.integration.testing.format.FormatTestUtils.compConfig;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SuppressWarnings("unused")
@SpringBootTest(classes = {XmlConfig.class, XmlTestMapperTest.Config.class, DateTimeConfig.class})
class XmlTestMapperTest {

    private final XmlMapper xmlMapper;

    @Autowired
    public XmlTestMapperTest(XmlTestMapper xmlTestMapper) {
        xmlMapper = (XmlMapper) (xmlTestMapper.unwrap()).disable(ToXmlGenerator.Feature.WRITE_XML_1_1);
    }

    static Object[][] data() throws UnknownHostException {
        return new Object[][]{
                {1, "\n<Integer>1</Integer>"},
                {"str", "\n<String>str</String>"},
                {new Value(null, null), """
<Value/>
"""},
                {new Value(null, "str"), """
<Value>
    <value>str</value>
</Value>
"""},
                {new Value(null, ""), """
<Value>
    <value></value>
</Value>
"""},
                {new Value(null, " "), """
<Value>
    <value> </value>
</Value>
"""},
                {new Value((byte) 12), """
<Value>
    <value type="Byte">12</value>
</Value>
"""},
                {new Value((short) 8), """
<Value>
    <value type="Short">8</value>
</Value>
"""},
                {new Value(12), """
<Value>
    <value type="Integer">12</value>
</Value>
"""},
                {new Value((long) 45), """
<Value>
    <value type="Long">45</value>
</Value>
"""},
                {new Value(2.4), """
<Value>
    <value type="Double">2.4</value>
</Value>
"""},
                {new Value((float) 1.22), """
<Value>
    <value type="Float">1.22</value>
</Value>
"""},
                {new Value((float) 1.22), """
<Value>
    <value type="Float">1.22</value>
</Value>
"""},
                {new Value(true), """
<Value>
    <value type="Boolean">true</value>
</Value>
"""},
                {new Value(false), """
<Value>
    <value type="Boolean">false</value>
</Value>
"""},
                {new Value('2'), """
<Value>
    <value type="Character">2</value>
</Value>
"""},
                {new Value(' '), """
<Value>
    <value type="Character"> </value>
</Value>
"""},
                {new Value(new BigDecimal("1.230000")), """
<Value>
    <value type="BigDecimal">1.23</value>
</Value>
"""},
                {new Value(new BigInteger("123456789012345678901234567890")), """
<Value>
    <value type="BigInteger">123456789012345678901234567890</value>
</Value>
"""},
                {new Value(Long.MAX_VALUE), """
<Value>
    <value type="Long">9223372036854775807</value>
</Value>
"""},
                {new Value(Long.MIN_VALUE), """
<Value>
    <value type="Long">-9223372036854775808</value>
</Value>
"""},
                {new Value(Double.NaN), """
<Value>
    <value type="Double">NaN</value>
</Value>
"""},
                {new Value(Double.POSITIVE_INFINITY), """
<Value>
    <value type="Double">Infinity</value>
</Value>
"""},
                {new Value(new byte[0]), """
<Value>
    <value type="byte[]"></value>
</Value>
"""},
                {new Value(ZoneId.of("Europe/Moscow")), """
<Value>
    <value type="ZoneId">Europe/Moscow</value>
</Value>
"""},
                {new Value(InetAddress.getByAddress("pinned-host", new byte[]{127, 0, 0, 1})), """
<Value>
    <value type="InetAddress">pinned-host/127.0.0.1</value>
</Value>
"""},
                {new Value(ZoneId.of("Z")), """
<Value>
    <value type="ZoneId">Z</value>
</Value>
"""},
                {new Value(new byte[]{1, 2, 3}), """
<Value>
    <value type="byte[]">AQID</value>
</Value>
"""},
                {new Value(new ByteArrayResource(new byte[]{3, 2, 1})), """
<Value>
    <value type="Resource">AwIB</value>
</Value>
"""},
                {new Value(new SecureRandom()), """
<Value>
    <value type="SecureRandom"></value>
</Value>
"""},
                {new Value(new LinkedMultiValueMapStringString(Map.of("k1", List.of("v1")))), """
<Value>
    <value type="LinkedMultiValueMapStringString">
        <k1>v1</k1>
    </value>
</Value>
"""},
                {new Value(new LinkedMultiValueMapStringObject(Map.of("k1", List.of(1.2f)))), """
<Value>
    <value type="LinkedMultiValueMapStringObject">
        <k1 type="Float">1.2</k1>
    </value>
</Value>
"""},
                {new Value(Arrays.asList(
                        null, List.of(),
                        List.of(List.of(1L, 2), Arrays.asList("s", null, false, null)),
                        List.of(List.of(5.0, 6.0f), Arrays.asList(null, 7, 8)))), """
<Value>
    <value type="ArrayList">
        <value xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
        <value type="ArrayList"/>
        <value type="ArrayList">
            <item type="ArrayList">
                <item type="Long">1</item>
                <item type="Integer">2</item>
            </item>
            <item type="ArrayList">
                <item>s</item>
                <item xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
                <item type="Boolean">false</item>
                <item xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
            </item>
        </value>
        <value type="ArrayList">
            <item type="ArrayList">
                <item type="Double">5.0</item>
                <item type="Float">6.0</item>
            </item>
            <item type="ArrayList">
                <item xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
                <item type="Integer">7</item>
                <item type="Integer">8</item>
            </item>
        </value>
    </value>
</Value>
"""},
                {new Value(new Object[]{null, List.of(), true, "s", new int[]{1, 2}}), """
<Value>
    <value type="Object[]">
        <value xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
        <value type="ArrayList"/>
        <value type="Boolean">true</value>
        <value>s</value>
        <value type="int[]">
            <item>1</item>
            <item>2</item>
        </value>
    </value>
</Value>
"""},
                {new Value(new Value("a", 1)), """
<Value>
    <value type="Value" attr="a">
        <value type="Integer">1</value>
    </value>
</Value>
"""},
                {new ListOfListOfListOfInt(Collections.singletonList(null)),
                        """
<root>
    <data xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
</root>
"""},
                {new ListOfListOfListOfInt(Arrays.asList(null, null)),
                        """
<root>
    <data xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    <data xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
</root>
"""},
                {new ListOfListOfListOfInt(Arrays.asList(null, List.of())),
                        """
<root>
    <data xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    <data/>
</root>
"""},
                {new ListOfListOfListOfInt(List.of(
                        List.of(List.of(1, 2), List.of(3, 4)),
                        List.of(List.of(5, 6), List.of(7, 8)))),
                        """
<root>
    <data>
        <data>
            <data>1</data>
            <data>2</data>
        </data>
        <data>
            <data>3</data>
            <data>4</data>
        </data>
    </data>
    <data>
        <data>
            <data>5</data>
            <data>6</data>
        </data>
        <data>
            <data>7</data>
            <data>8</data>
        </data>
    </data>
</root>
"""},
                {new ListOfListOfObject(Arrays.asList(null, Arrays.asList(null, List.of(), null))), """
<root>
    <data xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    <data>
        <data xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
        <data type="ArrayList"/>
        <data xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    </data>
</root>
"""},
                {new ListOfListOfObject(List.of(List.of(false, 2), List.of((byte) 3,
                        new TypeTest(1, true, null)))), """
<root>
    <data>
        <data type="Boolean">false</data>
        <data type="Integer">2</data>
    </data>
    <data>
        <data type="Byte">3</data>
        <data type="TypeTest">
            <id>1</id>
            <data type="Boolean">true</data>
        </data>
    </data>
</root>
"""},
                {new ListOfListOfObject(List.of(List.of(""))), """
<root>
    <data>
        <data></data>
    </data>
</root>
"""},
                {new ListOfListOfObject(List.of(List.of(" "))), """
<root>
    <data>
        <data> </data>
    </data>
</root>
"""},
                {new ListOfListOfObject(List.of(List.of())), """
<root>
    <data/>
</root>
"""},
                {new CreatorUnwrappedValue("k", 1), """
<CreatorUnwrappedValue key="k" utype="Integer">1</CreatorUnwrappedValue>
"""},
                {new CreatorUnwrappedValue("k", "s"), """
<CreatorUnwrappedValue key="k">s</CreatorUnwrappedValue>
"""},
                {new CreatorUnwrappedValue("k", new TypeTest(1, null, "s")), """
<CreatorUnwrappedValue key="k" utype="TypeTest">
    <id>1</id>
    <name>s</name>
</CreatorUnwrappedValue>
"""},
                {new LinkedMultiValueMapStringString(FormatTestUtils.map("k1", List.of("v1"), "k2", List.of("v2"))),
                        """
<LinkedMultiValueMapStringString>
    <k1>v1</k1>
    <k2>v2</k2>
</LinkedMultiValueMapStringString>
"""},
                {new LinkedMultiValueMapStringObject(Map.of("k", List.of(1L, true))),
                        """
<LinkedMultiValueMapStringObject>
    <k type="Long">1</k>
    <k type="Boolean">true</k>
</LinkedMultiValueMapStringObject>
"""},
                {new LinkedMultiValueMapStringObject(FormatTestUtils.map("k1", List.of("v1"), "k2", List.of("v2"))),
                        """
<LinkedMultiValueMapStringObject>
    <k1>v1</k1>
    <k2>v2</k2>
</LinkedMultiValueMapStringObject>
"""},
                {new MultiValueBean(), """
<MultiValueBean>
    <headers/>
    <name>after</name>
</MultiValueBean>
"""},
                {new MultiValueStringBean(), """
<MultiValueStringBean>
    <headers/>
    <name>after</name>
</MultiValueStringBean>
"""},
                {new TestContainer(), "<test type=\"Container\"/>\n"},
                {new TestCase(), "<test type=\"Case\"/>\n"},
                {new TestPart(), "<test type=\"Part\"/>\n"},
                {new Value(new ConverterToList("1", "2", "3")), """
<Value>
    <value type="ConverterToList">
        <value>1</value>
        <value>2</value>
        <value>3</value>
    </value>
</Value>
"""},
                {new ConverterOnField("all", "a,b,c, "), """
<root>
    <name>all</name>
    <list>a</list>
    <list>b</list>
    <list>c</list>
    <list> </list>
</root>
"""},
                {new IncludeAlways(null, null, null, null), """
<root>
    <id xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    <code xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    <attributes xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    <map xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
</root>
"""},
                {new IncludeAlways(1, "c", Collections.singletonList(null), Map.of("a", 1)), """
<root>
    <id>1</id>
    <code>c</code>
    <attributes>
        <attributes xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
    </attributes>
    <map>
        <a type="Integer">1</a>
    </map>
</root>
"""},
                {map(new LinkedHashMapObjectObject<>(), new TypeTest(1, null, "1"), new Value("a", 12L),
                        new TypeTest(2, null, "2"), null), """
<LinkedHashMapObjectObject>
    <entry>
        <key type="TypeTest">
            <id>1</id>
            <name>1</name>
        </key>
        <value type="Value" attr="a">
            <value type="Long">12</value>
        </value>
    </entry>
    <entry>
        <key type="TypeTest">
            <id>2</id>
            <name>2</name>
        </key>
    </entry>
</LinkedHashMapObjectObject>
"""},
                {new TypeTest(1, map(new LinkedHashMapObjectObject<>(), "k1", 1, "k2", "s"), "s"), """
<TypeTest>
    <id>1</id>
    <data type="LinkedHashMapObjectObject">
        <entry>
            <key>k1</key>
            <value type="Integer">1</value>
        </entry>
        <entry>
            <key>k2</key>
            <value>s</value>
        </entry>
    </data>
    <name>s</name>
</TypeTest>
"""},
                {new TypeTest(1, map(new LinkedHashMapStringObject<>(), "k",
                        map(new LinkedHashMapObjectObject<>(), "k1", 1, "k2", "s")), "s"), """
<TypeTest>
    <id>1</id>
    <data type="LinkedHashMapStringObject">
        <entry key="k" type="LinkedHashMapObjectObject">
            <entry>
                <key>k1</key>
                <value type="Integer">1</value>
            </entry>
            <entry>
                <key>k2</key>
                <value>s</value>
            </entry>
        </entry>
    </data>
    <name>s</name>
</TypeTest>
"""},
                {new TypeTest(1, map(new LinkedHashMapObjectObject<>(), "k",
                        map(new LinkedHashMapStringObject<>(), "k1", 1, "k2", "s")), "s"), """
<TypeTest>
    <id>1</id>
    <data type="LinkedHashMapObjectObject">
        <entry>
            <key>k</key>
            <value type="LinkedHashMapStringObject">
                <entry key="k1" type="Integer">1</entry>
                <entry key="k2">s</entry>
            </value>
        </entry>
    </data>
    <name>s</name>
</TypeTest>
"""},
                {map(new LinkedHashMapStringObject<>(), "k", List.of(1, 2, 3)), """
<LinkedHashMapStringObject>
    <entry key="k" type="ArrayList">
        <value type="Integer">1</value>
        <value type="Integer">2</value>
        <value type="Integer">3</value>
    </entry>
</LinkedHashMapStringObject>
"""},
                {map(new LinkedHashMapStringObject<>(), "k", new TypeTest(1, List.of(1, 2, 3), "s")), """
<LinkedHashMapStringObject>
    <entry key="k" type="TypeTest">
        <id>1</id>
        <data type="ArrayList">
            <data type="Integer">1</data>
            <data type="Integer">2</data>
            <data type="Integer">3</data>
        </data>
        <name>s</name>
    </entry>
</LinkedHashMapStringObject>
"""},
                {new TypeTest(1, map(new LinkedHashMapStringObject<>(), "k",
                        new TypeTest(null, List.of("1"), null)), "s"), """
<TypeTest>
    <id>1</id>
    <data type="LinkedHashMapStringObject">
        <entry key="k" type="TypeTest">
            <data type="ArrayList">
                <data>1</data>
            </data>
        </entry>
    </data>
    <name>s</name>
</TypeTest>
"""},
                {new TypeTest(1, map(new LinkedHashMapStringObject<>(), "k1", 1, "k2", "s", "k3", null), "s"), """
<TypeTest>
    <id>1</id>
    <data type="LinkedHashMapStringObject">
        <entry key="k1" type="Integer">1</entry>
        <entry key="k2">s</entry>
        <entry key="k3"/>
    </data>
    <name>s</name>
</TypeTest>
"""},
                {new TypeTest(1, map(new MapAttrNotWrapped<>(), "k1", 1, "k2", "s", "k3", null), "s"), """
<TypeTest>
    <id>1</id>
    <data type="MapAttrNotWrapped">
        <data key="k1" type="Integer">1</data>
        <data key="k2">s</data>
        <data key="k3"/>
    </data>
    <name>s</name>
</TypeTest>
"""},
                {new TypeTest(2, map(new MapElemNotWrapped<>(), new TypeTest(1, null, "1"),
                        new Value("a", 12L), "k1", 1, "k2", "s", "k3", null), "t"), """
<TypeTest>
    <id>2</id>
    <data type="MapElemNotWrapped">
        <data>
            <key type="TypeTest">
                <id>1</id>
                <name>1</name>
            </key>
            <value type="Value" attr="a">
                <value type="Long">12</value>
            </value>
        </data>
        <data>
            <key>k1</key>
            <value type="Integer">1</value>
        </data>
        <data>
            <key>k2</key>
            <value>s</value>
        </data>
        <data>
            <key>k3</key>
        </data>
    </data>
    <name>t</name>
</TypeTest>
"""},
                {new OrderBook(new TreeMap<>(Map.of(BigDecimal.valueOf(1.2), BigDecimal.valueOf(12.3),
                        BigDecimal.valueOf(1.33), BigDecimal.valueOf(16.3))),
                        new TreeMap<>(Map.of(BigDecimal.valueOf(11.2), BigDecimal.valueOf(122.32),
                                BigDecimal.valueOf(13.2), BigDecimal.valueOf(145.94)))), """
<OrderBook>
    <bid key="1.2">12.3</bid>
    <bid key="1.33">16.3</bid>
    <offer key="11.2">122.32</offer>
    <offer key="13.2">145.94</offer>
</OrderBook>
"""},
                {new OrderBookWrapped(new TreeMap<>(Map.of(BigDecimal.valueOf(1.2), BigDecimal.valueOf(12.3),
                        BigDecimal.valueOf(1.33), BigDecimal.valueOf(16.3))),
                        new TreeMap<>(Map.of(BigDecimal.valueOf(11.2), BigDecimal.valueOf(122.32),
                                BigDecimal.valueOf(13.2), BigDecimal.valueOf(145.94)))), """
<OrderBookWrapped>
    <bids>
        <entry key="1.2">12.3</entry>
        <entry key="1.33">16.3</entry>
    </bids>
    <offers>
        <entry key="11.2">122.32</entry>
        <entry key="13.2">145.94</entry>
    </offers>
</OrderBookWrapped>
"""},
                {KeyAsAttributeIterable.of(List.of(new AbstractMap.SimpleEntry<>("1k", "val1"),
                        new AbstractMap.SimpleEntry<>("2k", "val2"))), """
<KeyAsAttributeIterable>
    <val key="1k">val1</val>
    <val key="2k">val2</val>
</KeyAsAttributeIterable>
"""},
                {KeyAsAttributeIterator.of(Map.of("1k", "val1").entrySet().iterator()), """
<KeyAsAttributeIterator>
    <val key="1k">val1</val>
</KeyAsAttributeIterator>
"""},
                {KeyAsAttributeIteratorString.of(List.of("v1", "v2")), """
<KeyAsAttributeIteratorString>
    <val>v1</val>
    <val>v2</val>
</KeyAsAttributeIteratorString>
"""},
                {KeyAsAttributeList.of(Map.of("1k", "val1").entrySet().stream().toList()), """
<KeyAsAttributeList>
    <val key="1k">val1</val>
</KeyAsAttributeList>
"""},
                {KeyAsAttributeMap.of(Map.of("1k", "val1")), """
<KeyAsAttributeMap>
    <val key="1k">val1</val>
</KeyAsAttributeMap>
"""},
                {KeyAsAttributeNavigableMap.of(Map.of("1k", "val1")), """
<KeyAsAttributeNavigableMap>
    <val key="1k">val1</val>
</KeyAsAttributeNavigableMap>
"""},
                {new Value(ArrayList.class), """
<Value>
    <value type="Class">ArrayList</value>
</Value>
"""},
                {new Value(HashMap.class), """
<Value>
    <value type="Class">java.util.HashMap</value>
</Value>
"""},
                {new Value(new SyntheticParameterizedType(ArrayList.class, new Type[]{String.class})), """
<Value>
    <value type="Type">ArrayList&lt;String></value>
</Value>
"""},
                {new Value(new SyntheticGenericArrayType(new SyntheticGenericArrayType(Object.class))), """
<Value>
    <value type="Type">Object[][]</value>
</Value>
"""},
                {new Value(new SyntheticParameterizedType(LinkedHashMap.class, new Type[]{
                        new SyntheticWildcardType(new Type[]{Integer.class}, new Type[]{}),
                        new SyntheticParameterizedType(ArrayList.class, new Type[]{
                                new SyntheticWildcardType(new Type[]{Object.class}, new Type[]{String.class})
                        })
                })
                ), """
<Value>
    <value type="Type">LinkedHashMap&lt;? extends Integer, ArrayList&lt;? super String>></value>
</Value>
"""},
                {new Value(ParameterizedTypeReference.forType(ArrayList.class)), """
<Value>
    <value type="ParameterizedTypeReference">ArrayList</value>
</Value>
"""},
                {new Value(ParameterizedTypeReference.forType(
                        new SyntheticParameterizedType(ArrayList.class, new Type[]{String.class}))), """
<Value>
    <value type="ParameterizedTypeReference">ArrayList&lt;String></value>
</Value>
"""},
                {new Value(ParameterizedTypeReference.forType(
                        new SyntheticGenericArrayType(new SyntheticGenericArrayType(Object.class)))), """
<Value>
    <value type="ParameterizedTypeReference">Object[][]</value>
</Value>
"""},
                {new Value(ParameterizedTypeReference.forType(
                        new SyntheticParameterizedType(LinkedHashMap.class, new Type[]{
                                new SyntheticWildcardType(new Type[]{Integer.class}, new Type[]{}),
                                new SyntheticParameterizedType(ArrayList.class, new Type[]{
                                        new SyntheticWildcardType(new Type[]{Object.class}, new Type[]{String.class})
                                })
                        })
                )), """
<Value>
    <value type="ParameterizedTypeReference">LinkedHashMap&lt;? extends Integer, ArrayList&lt;? super String>></value>
</Value>
"""},
                {new Typed(new ArrayList<>(List.of(new TypeTest(1, null, "s"),
                        new TypeTest(2, null, "t"))),
                        map(new LinkedHashMap<>(), "k1", new TypeTest(3, null, "d"))), """
<Typed>
    <list>
        <id>1</id>
        <name>s</name>
    </list>
    <list>
        <id>2</id>
        <name>t</name>
    </list>
    <map>
        <k1>
            <id>3</id>
            <name>d</name>
        </k1>
    </map>
</Typed>
"""},
                {new Typed(new ArrayList<>(List.of(new TypeTest(1, null, "s"))), null), """
<Typed>
    <list>
        <id>1</id>
        <name>s</name>
    </list>
</Typed>
"""},
                {new ArrayList<>(List.of("1", "2", "3")), """
<ArrayList>
    <item>1</item>
    <item>2</item>
    <item>3</item>
</ArrayList>
"""},
                {new TypeTest(1, map(new LinkedHashMap<>(), "k1", 1, "k2", "s"), "s"), """
<TypeTest>
    <id>1</id>
    <data type="LinkedHashMap">
        <k1 type="Integer">1</k1>
        <k2>s</k2>
    </data>
    <name>s</name>
</TypeTest>
"""},
                {new TypeTest(1, new ArrayList<>(List.of("1", 2, 3.0)), "s"), """
<TypeTest>
    <id>1</id>
    <data type="ArrayList">
        <data>1</data>
        <data type="Integer">2</data>
        <data type="Double">3.0</data>
    </data>
    <name>s</name>
</TypeTest>
"""},
                {new TypeTest(null, null, ""), """
<TypeTest>
    <name></name>
</TypeTest>
"""},
                {new TypeTest(null, null, " "), """
<TypeTest>
    <name> </name>
</TypeTest>
"""},
                {new Value(PeriodDuration.valueOf("P1Y1M2DT23H59M59.999S")), """
<Value>
    <value type="PeriodDuration">P1Y1M2DT23H59M59.999S</value>
</Value>
"""},
                {TestMessage.testCase1(), """
<test type="Case" name="BugRepro">
    <inboundMessage type="TestMessage" connection="conn1">
        <key>k1</key>
        <headers/>
    </inboundMessage>
    <outboundMessage type="TestMessage" connection="conn1">
        <key>k2</key>
        <headers/>
    </outboundMessage>
</test>
"""},
                {BeanPropertyInitCase.testCase(), """
<test type="Case" name="case">
    <init type="BeanPropertyInit" applyTo="TestCase">
        <property bean="fieldAccessBean" name="activeFlag" type="Boolean">true</property>
        <property bean="fieldAccessBean" name="duration" type="PeriodDuration">PT5M</property>
        <property bean="fieldAccessBean" name="text">case</property>
        <property bean="fieldAccessBean" name="currencies" type="ArrayList">
            <value>RUB</value>
            <value>USD</value>
        </property>
        <property bean="fieldAccessBean" name="optional"/>
        <property bean="propertyAccessBean" name="label">case</property>
    </init>
</test>
"""},
                {BeanPropertyInitCase.testCaseWithTwoInits(), """
<test type="Case" name="twoInits">
    <init type="BeanPropertyInit" bean="fieldAccessBean">
        <property name="activeFlag" type="Boolean">true</property>
        <property name="duration" type="PeriodDuration">PT5M</property>
        <property name="text">case</property>
        <property name="optional"/>
    </init>
    <init type="BeanPropertyInit" applyTo="TestCase">
        <property bean="propertyAccessBean" name="label">case</property>
    </init>
</test>
"""},
                {testHooks(), """
<test type="Case" name="testHooks">
    <before bean="b" method="m"/>
    <before applyTo="TestLeaf" bean="b2" method="m2">
        <arg>hello</arg>
        <arg type="Integer">7</arg>
    </before>
    <bean>b</bean>
    <method>m</method>
    <after bean="cleanup" method="clean"/>
    <after applyTo="TestPart" bean="cleanup2" method="clean2"/>
</test>
"""},
                {new UnwrappedTypeHolder(new UnwrappedTypeField("k", 1),
                        UnwrappedTypeClass.of(new TypeTest(1, null, "s")),
                        UnwrappedTypePrecedence.of(new ArrayList<>(List.of(1, 2)))), """
<UnwrappedTypeHolder>
    <field key="k" kind="Integer">1</field>
    <typedClass kind="TypeTest">
        <id>1</id>
        <name>s</name>
    </typedClass>
    <precedence fieldKind="ArrayList">
        <value type="Integer">1</value>
        <value type="Integer">2</value>
    </precedence>
</UnwrappedTypeHolder>
"""},
                {new UnwrappedTypeHolder(new UnwrappedTypeField("k", new ToStringScalar("PT5M")), null, null), """
<UnwrappedTypeHolder>
    <field key="k" kind="ToStringScalar">PT5M</field>
</UnwrappedTypeHolder>
"""},
                {new UnwrappedTypeHolder(new UnwrappedTypeField("k", new char[]{'a', 'b'}), null, null), """
<UnwrappedTypeHolder>
    <field key="k" kind="char[]">ab</field>
</UnwrappedTypeHolder>
"""},
                {TextContentBean.of("k", "text"), """
<TextContentBean key="k">text</TextContentBean>
"""},
                {TextContentBean.of(null, "text"), """
<TextContentBean>text</TextContentBean>
"""},
                {TestMessage.testCase2(), """
<test type="Case" name="EmptyByteKey">
    <inboundMessage type="TestMessage" connection="conn1">
        <key type="byte[]"></key>
        <headers/>
    </inboundMessage>
    <outboundMessage type="TestMessage" connection="conn1">
        <key type="byte[]">AQID</key>
        <headers/>
    </outboundMessage>
</test>
"""},
                {FormatTestUtils.diffInsertUpdateDelete(), """
<test type="Case" name="diff insert, update and delete">
    <diff storage="dataSource">
        <insert key="users/1" type="User">
            <name>Ivan</name>
        </insert>
        <update key="orders/100">
            <status>PAID</status>
        </update>
        <delete key="orders/101"/>
    </diff>
</test>
"""},
                {FormatTestUtils.diffNullValue(), """
<test type="Case" name="diff null value">
    <diff storage="dataSource">
        <update key="orders/100">
            <note xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
        </update>
    </diff>
</test>
"""},
                {FormatTestUtils.diffAttributeNames(), """
<test type="Case" name="diff fields named as attributes">
    <diff storage="dataSource">
        <update key="orders/100" type="Order">
            <key>abc</key>
            <type>LIMIT</type>
        </update>
    </diff>
</test>
"""},
                {FormatTestUtils.diffNestedObject(), """
<test type="Case" name="diff nested object">
    <diff storage="dataSource">
        <update key="orders/100">
            <profile>
                <name>Ivan</name>
                <insert key="age" type="Integer">5</insert>
            </profile>
        </update>
    </diff>
</test>
"""},
                {FormatTestUtils.diffObjectKey(), """
<test type="Case" name="diff object key">
    <diff storage="dataSource">
        <insert type="MD">
            <key type="MDKey">
                <exchange>MOEX</exchange>
                <classCode>TQCB</classCode>
                <ticker>SBER</ticker>
            </key>
            <value>
                <closePrice type="BigDecimal">259.43</closePrice>
            </value>
        </insert>
        <delete>
            <key type="MDKey">
                <exchange>MOEX</exchange>
                <classCode>TQCB</classCode>
                <ticker>SBER</ticker>
            </key>
        </delete>
    </diff>
</test>
"""},
                {FormatTestUtils.stubCallCase(), """
<test type="Case" name="stub call options">
    <stubCall name="converter" method="convert" anyArgs="true" repeatLast="true">
        <arg>value</arg>
        <arg any="true"/>
        <result type="CallRealMethod"/>
    </stubCall>
    <webStubCall name="default" anyArgs="true" repeatLast="true">
        <response status="200">
            <body>ok</body>
        </response>
    </webStubCall>
</test>
"""},
                {FormatTestUtils.stubCallArgChangeCase(), """
<test type="Case" name="stub call arg changes">
    <stubCall name="argService" method="process">
        <arg any="true"/>
        <arg any="true"/>
        <arg any="true"/>
        <argChange index="1" type="byte[]">BAUG</argChange>
        <argChange index="1" type="byte[]"></argChange>
        <argChange index="0" type="ArrayList"/>
        <argChange index="0" type="ArrayList">
            <value>a</value>
            <value xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:nil="true"/>
        </argChange>
        <argChange index="0" type="ArrayList">
            <value>one</value>
        </argChange>
        <result type="Integer">1</result>
        <result type="Integer">2</result>
    </stubCall>
</test>
"""},
                {FormatTestUtils.stubCallArgChangeCollectionsCase(), """
<test type="Case" name="stub call collection arg changes">
    <stubCall name="collector" method="populate">
        <arg any="true"/>
        <arg any="true"/>
        <arg any="true"/>
        <argChange index="0" type="LinkedHashSet"/>
        <argChange index="1" type="LinkedHashSet">
            <value>x</value>
            <value>y</value>
        </argChange>
        <argChange index="2" type="LinkedHashMap"/>
        <argChange index="2" type="LinkedHashMap">
            <k1>v1</k1>
            <k2 type="Integer">2</k2>
        </argChange>
    </stubCall>
</test>
"""},
                {FormatTestUtils.stubCallArgChangeMapTypeKeyCase(), """
<test type="Case" name="stub call map type key arg change">
    <stubCall name="collector" method="populate">
        <arg any="true"/>
        <argChange index="0" type="LinkedHashMap">
            <k1>v1</k1>
            <type>v</type>
            <k2 type="Integer">2</k2>
        </argChange>
    </stubCall>
</test>
"""},
                {FormatTestUtils.diffKeyAttributeAndKeyField(), """
<test type="Case" name="diff key attribute and key field">
    <diff storage="dataSource">
        <update key="orders/100" type="Order">
            <key>abc</key>
        </update>
    </diff>
</test>
"""},
                {FormatTestUtils.diffKeylessInsertWithKeyField(), """
<test type="Case" name="diff keyless insert with key field">
    <diff storage="dataSource">
        <insert type="Order">
            <key>abc</key>
            <status>PAID</status>
        </insert>
    </diff>
</test>
"""},
                {FormatTestUtils.diffObjectKeyScalarValue(), """
<test type="Case" name="diff object key with scalar value">
    <diff storage="dataSource">
        <insert type="MD">
            <key type="MDKey">
                <ticker>SBER</ticker>
            </key>
            <value>one</value>
        </insert>
    </diff>
</test>
"""},
        };
    }

    @ParameterizedTest
    @MethodSource("data")
    void serialize(Object o, String xml) throws JsonProcessingException {
        Class<?> cls = o.getClass();
        if (o instanceof io.github.dimkich.integration.testing.Test) {
            cls = io.github.dimkich.integration.testing.Test.class;
        }
        assertEquals(xml.replaceAll("\n", System.lineSeparator()),
                xmlMapper.writerFor(cls).writeValueAsString(o));
    }

    @ParameterizedTest
    @MethodSource("data")
    void deserialize(Object o, String xml) throws JsonProcessingException {
        assertThat(xmlMapper.readValue(xml, o.getClass())).usingRecursiveComparison(compConfig).isEqualTo(o);
    }

    @ParameterizedTest
    @MethodSource("data")
    void deserializeTokens(Object o, String xml) throws IOException {
        JsonParser p = xmlMapper.createParser(xml);
        p.nextToken();
        TokenBuffer buffer = xmlMapper.getDeserializationContext().bufferForInputBuffering(p);
        buffer.copyCurrentStructure(p);
        p = buffer.asParserOnFirstToken();
        assertThat(o).usingRecursiveComparison(compConfig).isEqualTo(p.readValueAs(o.getClass()));
    }

    @org.junit.jupiter.api.Test
    void deserializeEmptyByteArrayArgChangeInBothTagForms() throws IOException {
        for (String element : List.of(
                "<argChange index=\"0\" type=\"byte[]\"/>",
                "<argChange index=\"0\" type=\"byte[]\"></argChange>")) {
            TestCase test = xmlMapper.readValue("<test type=\"Case\" name=\"t\">"
                    + "<stubCall name=\"s\" method=\"m\">" + element + "</stubCall></test>", TestCase.class);
            StubCall stubCall = test.getStubCall().get(0);
            byte[] value = (byte[]) stubCall.getArgChange().get(0).getValue();
            assertEquals(0, value.length);
        }
    }

    @org.junit.jupiter.api.Test
    void deserializeEmptyTypedPropertyEntry() throws IOException {
        BeanPropertyInit init = xmlMapper.readValue(
                "<BeanPropertyInit><property name=\"currencies\" type=\"ArrayList\"/></BeanPropertyInit>",
                BeanPropertyInit.class);
        assertEquals(List.of(), init.getProperties().get(0).getValue());
    }

    @Configuration
    static class Config {
        @Bean
        TestSetupModule testModule() {
            return new TestSetupModule()
                    .addParentType(AbstractMessage.class)
                    .addParentType(TestInit.class)
                    .addSubTypes(MapElemNotWrapped.class, MapAttrNotWrapped.class, TypeTest.class, Value.class,
                            ConverterToList.class, TestMessage.class, BeanPropertyInit.class,
                            ToStringScalar.class)
                    .addJacksonModule(new SimpleModule()
                            .addSerializer(ToStringScalar.class, ToStringSerializer.instance));
        }
    }

    static TestCase testHooks() {
        TestCase testCase = new TestCase();
        testCase.setName("testHooks");
        testCase.setBean("b");
        testCase.setMethod("m");
        testCase.getBefore().add(testHook(null, "b", "m"));
        TestHook withArgs = testHook(Test.Scope.TestLeaf, "b2", "m2");
        withArgs.setArgs(List.of("hello", 7));
        testCase.getBefore().add(withArgs);
        testCase.getAfter().add(testHook(null, "cleanup", "clean"));
        testCase.getAfter().add(testHook(Test.Scope.TestPart, "cleanup2", "clean2"));
        return testCase;
    }

    static TestHook testHook(Test.Scope applyTo, String name, String method) {
        TestHook hook = new TestHook();
        hook.setApplyTo(applyTo);
        hook.setBean(name);
        hook.setMethod(method);
        return hook;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    static class Typed {
        private List<TypeTest> list = new ArrayList<>();
        private Map<String, TypeTest> map = new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    static <K, V> Map<K, V> map(Map<K, V> map, Object... keyValues) {
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((K) keyValues[i], (V) keyValues[i + 1]);
        }
        return map;
    }
}