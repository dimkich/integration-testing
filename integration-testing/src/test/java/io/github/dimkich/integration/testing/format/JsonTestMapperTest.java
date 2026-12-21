package io.github.dimkich.integration.testing.format;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.TestCase;
import io.github.dimkich.integration.testing.TestContainer;
import io.github.dimkich.integration.testing.TestPart;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.date.time.DateTimeConfig;
import io.github.dimkich.integration.testing.date.time.PeriodDuration;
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
import io.github.dimkich.integration.testing.format.json.JsonConfig;
import io.github.dimkich.integration.testing.format.json.JsonTestMapper;
import io.github.dimkich.integration.testing.initialization.TestInit;
import io.github.dimkich.integration.testing.initialization.bean.property.BeanPropertyInit;
import io.github.dimkich.integration.testing.message.AbstractMessage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.SecureRandom;
import java.time.ZoneId;
import java.util.*;

import static io.github.dimkich.integration.testing.format.FormatTestUtils.compConfig;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(classes = {JsonConfig.class, JsonTestMapperTest.Config.class, DateTimeConfig.class})
class JsonTestMapperTest {
    private final JsonMapper jsonMapper;

    @Autowired
    public JsonTestMapperTest(JsonTestMapper jsonTestMapper) {
        jsonMapper = jsonTestMapper.unwrap();
        jsonMapper.disable(SerializationFeature.INDENT_OUTPUT);
    }

    static Object[][] data() throws UnknownHostException {
        return new Object[][]{
                {1, "1"},
                {"str", "\"str\""},
                {new Value(null, null), "{}"},
                {new Value(null, "str"), "{\"value\":\"str\"}"},
                {new Value(null, ""), "{\"value\":\"\"}"},
                {new Value(null, " "), "{\"value\":\" \"}"},
                {new Value((byte) 12), "{\"value\":[\"Byte\",12]}"},
                {new Value((short) 8), "{\"value\":[\"Short\",8]}"},
                {new Value(12), "{\"value\":12}"},
                {new Value((long) 45), "{\"value\":[\"Long\",45]}"},
                {new Value(2.4), "{\"value\":2.4}"},
                {new Value((float) 1.22), "{\"value\":[\"Float\",1.22]}"},
                {new Value((float) 1.22), "{\"value\":[\"Float\",1.22]}"},
                {new Value(true), "{\"value\":true}"},
                {new Value(false), "{\"value\":false}"},
                {new Value('2'), "{\"value\":[\"Character\",\"2\"]}"},
                {new Value(' '), "{\"value\":[\"Character\",\" \"]}"},
                {new Value(new BigDecimal("1.230000")), "{\"value\":[\"BigDecimal\",\"1.23\"]}"},
                {new Value(ZoneId.of("Europe/Moscow")), "{\"value\":[\"ZoneId\",\"Europe/Moscow\"]}"},
                {new Value(InetAddress.getByAddress("pinned-host", new byte[]{127, 0, 0, 1})),
                        "{\"value\":[\"InetAddress\",\"pinned-host/127.0.0.1\"]}"},
                {new Value(ZoneId.of("Z")), "{\"value\":[\"ZoneId\",\"Z\"]}"},
                {new Value(new byte[]{1, 2, 3}), "{\"value\":[\"byte[]\",\"AQID\"]}"},
                {new Value(new ByteArrayResource(new byte[]{3, 2, 1})), "{\"value\":[\"Resource\",\"AwIB\"]}"},
                {new Value(new SecureRandom()), "{\"value\":[\"SecureRandom\",\"\"]}"},
                {new Value(new LinkedMultiValueMapStringString(Map.of("k1", List.of("v1")))),
                        "{\"value\":{\"type\":\"LinkedMultiValueMapStringString\",\"k1\":[\"v1\"]}}"},
                {new Value(new LinkedMultiValueMapStringObject(Map.of("k1", List.of(1.2f)))),
                        "{\"value\":{\"type\":\"LinkedMultiValueMapStringObject\",\"k1\":[[\"Float\",1.2]]}}"},
                {new Value(Arrays.asList(null, List.of(), List.of(List.of(1L, 2), Arrays.asList("s", null, false, null)),
                        List.of(List.of(5.0, 6.0f), Arrays.asList(null, 7, 8)))),
                        "{\"value\":[\"ArrayList\",[null,[\"ArrayList\",[]],[\"ArrayList\",[[\"ArrayList\",[[\"Long\",1],2]],[\"ArrayList\",[\"s\",null,false,null]]]],[\"ArrayList\",[[\"ArrayList\",[5.0,[\"Float\",6.0]]],[\"ArrayList\",[null,7,8]]]]]]}"},
                {new Value(new Object[]{null, List.of(), true, "s", new int[]{1, 2}}),
                        "{\"value\":[\"Object[]\",[null,[\"ArrayList\",[]],true,\"s\",[\"int[]\",[1,2]]]]}"},
                {new Value(new TestContainer()), "{\"value\":{\"type\":\"Container\"}}"},
                {new Value(new Value("a", 1)), "{\"value\":{\"type\":\"Value\",\"attr\":\"a\",\"value\":1}}"},
                {new ListOfListOfListOfInt(Collections.singletonList(null)), "{\"data\":[null]}"},
                {new ListOfListOfListOfInt(Arrays.asList(null, null)), "{\"data\":[null,null]}"},
                {new ListOfListOfListOfInt(Arrays.asList(null, List.of())), "{\"data\":[null,[]]}"},
                {new ListOfListOfListOfInt(List.of(List.of(List.of(1, 2), List.of(3, 4)), List.of(List.of(5, 6), List.of(7, 8)))),
                        "{\"data\":[[[1,2],[3,4]],[[5,6],[7,8]]]}"},
                {new ListOfListOfObject(Arrays.asList(null, Arrays.asList(null, List.of(), null))),
                        "{\"data\":[null,[null,[\"ArrayList\",[]],null]]}"},
                {new ListOfListOfObject(List.of(List.of(false, 2), List.of((byte) 3,
                        new TypeTest(1, true, null)))),
                        "{\"data\":[[false,2],[[\"Byte\",3],{\"type\":\"TypeTest\",\"id\":1,\"data\":true}]]}"},
                {new ListOfListOfObject(List.of(List.of(""))), "{\"data\":[[\"\"]]}"},
                {new ListOfListOfObject(List.of(List.of(" "))), "{\"data\":[[\" \"]]}"},
                {new ListOfListOfObject(List.of(List.of())), "{\"data\":[[]]}"},
                {new LinkedMultiValueMapStringString(FormatTestUtils.map("k1", List.of("v1"), "k2", List.of("v2"))),
                        "{\"k1\":[\"v1\"],\"k2\":[\"v2\"]}"},
                {new LinkedMultiValueMapStringObject(Map.of("k", List.of(1L, true))), "{\"k\":[[\"Long\",1],true]}"},
                {new LinkedMultiValueMapStringObject(FormatTestUtils.map("k1", List.of("v1"), "k2", List.of("v2"))),
                        "{\"k1\":[\"v1\"],\"k2\":[\"v2\"]}"},
                {new MultiValueBean(), "{\"headers\":{},\"name\":\"after\"}"},
                {new MultiValueStringBean(), "{\"headers\":{},\"name\":\"after\"}"},
                {new TestContainer(), "{\"type\":\"Container\"}"},
                {new TestCase(), "{\"type\":\"Case\"}"},
                {new TestPart(), "{\"type\":\"Part\"}"},
                {new Value(new ConverterToList("1", "2", "3")),
                        "{\"value\":[\"ConverterToList\",[\"1\",\"2\",\"3\"]]}"},
                {new ConverterOnField("all", "a,b,c, "),
                        "{\"name\":\"all\",\"list\":[\"a\",\"b\",\"c\",\" \"]}"},
                {new IncludeAlways(null, null, null, null),
                        "{\"id\":null,\"code\":null,\"attributes\":null,\"map\":null}"},
                {new IncludeAlways(1, "c", Collections.singletonList(null), Map.of("a", 1)),
                        "{\"id\":1,\"code\":\"c\",\"attributes\":[null],\"map\":{\"a\":1}}"},
                {map(new LinkedHashMapObjectObject<>(), new TypeTest(1, null, "1"), new Value("a", 12L),
                        new TypeTest(2, null, "2"), null),
                        "{\"entry\":[{\"key\":{\"type\":\"TypeTest\",\"id\":1,\"name\":\"1\"},\"value\":{\"type\":\"Value\",\"attr\":\"a\",\"value\":[\"Long\",12]}},{\"key\":{\"type\":\"TypeTest\",\"id\":2,\"name\":\"2\"}}]}"},
                {new TypeTest(1, map(new LinkedHashMapObjectObject<>(), "k1", 1, "k2", "s"), "s"),
                        "{\"id\":1,\"data\":{\"type\":\"LinkedHashMapObjectObject\",\"entry\":[{\"key\":\"k1\",\"value\":1},{\"key\":\"k2\",\"value\":\"s\"}]},\"name\":\"s\"}"},
                {new TypeTest(1, map(new LinkedHashMapStringObject<>(), "k1", 1, "k2", "s", "k3", null), ""),
                        "{\"id\":1,\"data\":{\"type\":\"LinkedHashMapStringObject\",\"entry\":[{\"key\":\"k1\",\"value\":1},{\"key\":\"k2\",\"value\":\"s\"},{\"key\":\"k3\"}]},\"name\":\"\"}"},
                {new TypeTest(1, map(new MapAttrNotWrapped<>(), "k1", 1, "k2", "s", "k3", null), "s"),
                        "{\"id\":1,\"data\":[\"MapAttrNotWrapped\",[{\"key\":\"k1\",\"value\":1},{\"key\":\"k2\",\"value\":\"s\"},{\"key\":\"k3\"}]],\"name\":\"s\"}"},
                {new TypeTest(2, map(new MapElemNotWrapped<>(), new TypeTest(1, null, "1"),
                        new Value("a", 12L), "k1", 1, "k2", "s", "k3", null), "t"),
                        "{\"id\":2,\"data\":[\"MapElemNotWrapped\",[{\"key\":{\"type\":\"TypeTest\",\"id\":1,\"name\":\"1\"},\"value\":{\"type\":\"Value\",\"attr\":\"a\",\"value\":[\"Long\",12]}},{\"key\":\"k1\",\"value\":1},{\"key\":\"k2\",\"value\":\"s\"},{\"key\":\"k3\"}]],\"name\":\"t\"}"},
                {new OrderBook(new TreeMap<>(Map.of(BigDecimal.valueOf(1.2), BigDecimal.valueOf(12.3),
                        BigDecimal.valueOf(1.33), BigDecimal.valueOf(16.3))),
                        new TreeMap<>(Map.of(BigDecimal.valueOf(11.2), BigDecimal.valueOf(122.32),
                                BigDecimal.valueOf(13.2), BigDecimal.valueOf(145.94)))),
                        "{\"bid\":[{\"key\":\"1.2\",\"value\":\"12.3\"},{\"key\":\"1.33\",\"value\":\"16.3\"}],\"offer\":[{\"key\":\"11.2\",\"value\":\"122.32\"},{\"key\":\"13.2\",\"value\":\"145.94\"}]}"},
                {new OrderBookWrapped(new TreeMap<>(Map.of(BigDecimal.valueOf(1.2), BigDecimal.valueOf(12.3),
                        BigDecimal.valueOf(1.33), BigDecimal.valueOf(16.3))),
                        new TreeMap<>(Map.of(BigDecimal.valueOf(11.2), BigDecimal.valueOf(122.32),
                                BigDecimal.valueOf(13.2), BigDecimal.valueOf(145.94)))),
                        "{\"bids\":{\"entry\":[{\"key\":\"1.2\",\"value\":\"12.3\"},{\"key\":\"1.33\",\"value\":\"16.3\"}]},\"offers\":{\"entry\":[{\"key\":\"11.2\",\"value\":\"122.32\"},{\"key\":\"13.2\",\"value\":\"145.94\"}]}}"},
                {KeyAsAttributeIterator.of(Map.of("1k", "val1").entrySet().iterator()), "{\"val\":[{\"key\":\"1k\",\"value\":\"val1\"}]}"},
                {KeyAsAttributeIteratorString.of(List.of("v1", "v2")), "{\"val\":[\"v1\",\"v2\"]}"},
                {KeyAsAttributeList.of(Map.of("1k", "val1").entrySet().stream().toList()), "{\"val\":[{\"key\":\"1k\",\"value\":\"val1\"}]}"},
                {KeyAsAttributeMap.of(Map.of("1k", "val1")), "{\"val\":[{\"key\":\"1k\",\"value\":\"val1\"}]}"},
                {KeyAsAttributeNavigableMap.of(Map.of("1k", "val1")), "{\"val\":[{\"key\":\"1k\",\"value\":\"val1\"}]}"},
                {new Value(ArrayList.class), "{\"value\":[\"Class\",\"ArrayList\"]}"},
                {new Value(HashMap.class), "{\"value\":[\"Class\",\"java.util.HashMap\"]}"},
                {new Value(new SyntheticParameterizedType(ArrayList.class, new Type[]{String.class})),
                        "{\"value\":[\"Type\",\"ArrayList<String>\"]}"},
                {new Value(new SyntheticGenericArrayType(new SyntheticGenericArrayType(Object.class))),
                        "{\"value\":[\"Type\",\"Object[][]\"]}"},
                {new Value(new SyntheticParameterizedType(LinkedHashMap.class, new Type[]{
                        new SyntheticWildcardType(new Type[]{Integer.class}, new Type[]{}),
                        new SyntheticParameterizedType(ArrayList.class, new Type[]{
                                new SyntheticWildcardType(new Type[]{Object.class}, new Type[]{String.class})
                        })
                })
                ),
                        "{\"value\":[\"Type\",\"LinkedHashMap<? extends Integer, ArrayList<? super String>>\"]}"},
                {new Value(ParameterizedTypeReference.forType(ArrayList.class)),
                        "{\"value\":[\"ParameterizedTypeReference\",\"ArrayList\"]}"},
                {new Value(ParameterizedTypeReference.forType(
                        new SyntheticParameterizedType(ArrayList.class, new Type[]{String.class}))),
                        "{\"value\":[\"ParameterizedTypeReference\",\"ArrayList<String>\"]}"},
                {new Value(ParameterizedTypeReference.forType(
                        new SyntheticGenericArrayType(new SyntheticGenericArrayType(Object.class)))),
                        "{\"value\":[\"ParameterizedTypeReference\",\"Object[][]\"]}"},
                {new Value(ParameterizedTypeReference.forType(
                        new SyntheticParameterizedType(LinkedHashMap.class, new Type[]{
                                new SyntheticWildcardType(new Type[]{Integer.class}, new Type[]{}),
                                new SyntheticParameterizedType(ArrayList.class, new Type[]{
                                        new SyntheticWildcardType(new Type[]{Object.class}, new Type[]{String.class})
                                })
                        })
                )), "{\"value\":[\"ParameterizedTypeReference\",\"LinkedHashMap<? extends Integer, ArrayList<? super String>>\"]}"},
                {new Value(PeriodDuration.valueOf("P1Y1M2DT23H59M59.999S")), "{\"value\":[\"PeriodDuration\",\"P1Y1M2DT23H59M59.999S\"]}"},
                {TextContentBean.of("k", "text"), "{\"key\":\"k\",\"content\":\"text\"}"},
                {TextContentBean.of(null, "text"), "{\"content\":\"text\"}"},
                {TestMessage.testCase1(), "{\"type\":\"Case\",\"name\":\"BugRepro\",\"inboundMessage\":{\"type\":\"TestMessage\",\"connection\":\"conn1\",\"key\":\"k1\",\"headers\":{}},\"outboundMessage\":[{\"type\":\"TestMessage\",\"connection\":\"conn1\",\"key\":\"k2\",\"headers\":{}}]}"},
                {TestMessage.testCase2(), "{\"type\":\"Case\",\"name\":\"EmptyByteKey\",\"inboundMessage\":{\"type\":\"TestMessage\",\"connection\":\"conn1\",\"key\":[\"byte[]\",\"\"],\"headers\":{}},\"outboundMessage\":[{\"type\":\"TestMessage\",\"connection\":\"conn1\",\"key\":[\"byte[]\",\"AQID\"],\"headers\":{}}]}"},
                {BeanPropertyInitCase.testCase(), "{\"type\":\"Case\",\"name\":\"case\",\"init\":[{\"type\":\"BeanPropertyInit\",\"applyTo\":\"TestCase\",\"property\":[{\"bean\":\"fieldAccessBean\",\"name\":\"activeFlag\",\"value\":true},{\"bean\":\"fieldAccessBean\",\"name\":\"duration\",\"value\":[\"PeriodDuration\",\"PT5M\"]},{\"bean\":\"fieldAccessBean\",\"name\":\"text\",\"value\":\"case\"},{\"bean\":\"fieldAccessBean\",\"name\":\"currencies\",\"value\":[\"ArrayList\",[\"RUB\",\"USD\"]]},{\"bean\":\"fieldAccessBean\",\"name\":\"optional\"},{\"bean\":\"propertyAccessBean\",\"name\":\"label\",\"value\":\"case\"}]}]}"},
                {BeanPropertyInitCase.testCaseWithTwoInits(), "{\"type\":\"Case\",\"name\":\"twoInits\",\"init\":[{\"type\":\"BeanPropertyInit\",\"bean\":\"fieldAccessBean\",\"property\":[{\"name\":\"activeFlag\",\"value\":true},{\"name\":\"duration\",\"value\":[\"PeriodDuration\",\"PT5M\"]},{\"name\":\"text\",\"value\":\"case\"},{\"name\":\"optional\"}]},{\"type\":\"BeanPropertyInit\",\"applyTo\":\"TestCase\",\"property\":[{\"bean\":\"propertyAccessBean\",\"name\":\"label\",\"value\":\"case\"}]}]}"},
                {testHooks(), "{\"type\":\"Case\",\"name\":\"testHooks\",\"before\":[{\"bean\":\"b\",\"method\":\"m\"},{\"applyTo\":\"TestLeaf\",\"bean\":\"b2\",\"method\":\"m2\",\"args\":[\"hello\",7]}],\"bean\":\"b\",\"method\":\"m\",\"after\":[{\"bean\":\"cleanup\",\"method\":\"clean\"},{\"applyTo\":\"TestPart\",\"bean\":\"cleanup2\",\"method\":\"clean2\"}]}"},
                {FormatTestUtils.stubCallCase(), "{\"type\":\"Case\",\"name\":\"stub call options\",\"stubCall\":[{\"name\":\"converter\",\"method\":\"convert\",\"args\":[\"value\",{\"any\":true}],\"anyArgs\":true,\"repeatLast\":true,\"result\":[{\"type\":\"CallRealMethod\"}]}],\"webStubCall\":[{\"name\":\"default\",\"anyArgs\":true,\"repeatLast\":true,\"response\":[{\"status\":200,\"body\":\"ok\"}]}]}"},
                {FormatTestUtils.stubCallArgChangeCase(), "{\"type\":\"Case\",\"name\":\"stub call arg changes\",\"stubCall\":[{\"name\":\"argService\",\"method\":\"process\",\"args\":[{\"any\":true},{\"any\":true},{\"any\":true}],\"argChange\":[{\"index\":1,\"value\":[\"byte[]\",\"BAUG\"]},{\"index\":1,\"value\":[\"byte[]\",\"\"]},{\"index\":0,\"value\":[\"ArrayList\",[]]},{\"index\":0,\"value\":[\"ArrayList\",[\"a\",null]]},{\"index\":0,\"value\":[\"ArrayList\",[\"one\"]]}],\"result\":[1,2]}]}"},
                {FormatTestUtils.stubCallArgChangeCollectionsCase(), "{\"type\":\"Case\",\"name\":\"stub call collection arg changes\",\"stubCall\":[{\"name\":\"collector\",\"method\":\"populate\",\"args\":[{\"any\":true},{\"any\":true},{\"any\":true}],\"argChange\":[{\"index\":0,\"value\":[\"LinkedHashSet\",[]]},{\"index\":1,\"value\":[\"LinkedHashSet\",[\"x\",\"y\"]]},{\"index\":2,\"value\":{\"type\":\"LinkedHashMap\"}},{\"index\":2,\"value\":{\"type\":\"LinkedHashMap\",\"k1\":\"v1\",\"k2\":2}}]}]}"},
                {FormatTestUtils.diffInsertUpdateDelete(), "{\"type\":\"Case\",\"name\":\"diff insert, update and delete\",\"diff\":[{\"storage\":\"dataSource\",\"entries\":[{\"operation\":\"insert\",\"key\":\"users/1\",\"type\":\"User\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"name\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"Ivan\"}}]}},{\"operation\":\"update\",\"key\":\"orders/100\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"status\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"PAID\"}}]}},{\"operation\":\"delete\",\"key\":\"orders/101\",\"attributes\":{}}]}]}"},
                {FormatTestUtils.diffNullValue(), "{\"type\":\"Case\",\"name\":\"diff null value\",\"diff\":[{\"storage\":\"dataSource\",\"entries\":[{\"operation\":\"update\",\"key\":\"orders/100\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"note\",\"attributes\":{},\"value\":{\"type\":\"DiffNullValue\"}}]}}]}]}"},
                {FormatTestUtils.diffAttributeNames(), "{\"type\":\"Case\",\"name\":\"diff fields named as attributes\",\"diff\":[{\"storage\":\"dataSource\",\"entries\":[{\"operation\":\"update\",\"key\":\"orders/100\",\"type\":\"Order\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"key\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"abc\"}},{\"operation\":\"update\",\"key\":\"type\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"LIMIT\"}}]}}]}]}"},
                {FormatTestUtils.diffNestedObject(), "{\"type\":\"Case\",\"name\":\"diff nested object\",\"diff\":[{\"storage\":\"dataSource\",\"entries\":[{\"operation\":\"update\",\"key\":\"orders/100\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"profile\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"name\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"Ivan\"}},{\"operation\":\"insert\",\"key\":\"age\",\"type\":\"Integer\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"5\"}}]}}]}}]}]}"},
                {FormatTestUtils.diffObjectKey(), "{\"type\":\"Case\",\"name\":\"diff object key\",\"diff\":[{\"storage\":\"dataSource\",\"entries\":[{\"operation\":\"insert\",\"key\":{\"type\":\"MDKey\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"exchange\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"MOEX\"}},{\"operation\":\"update\",\"key\":\"classCode\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"TQCB\"}},{\"operation\":\"update\",\"key\":\"ticker\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"SBER\"}}]}},\"type\":\"MD\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"closePrice\",\"type\":\"BigDecimal\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"259.43\"}}]}},{\"operation\":\"delete\",\"key\":{\"type\":\"MDKey\",\"attributes\":{},\"value\":{\"type\":\"DiffObjectValue\",\"fields\":[{\"operation\":\"update\",\"key\":\"exchange\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"MOEX\"}},{\"operation\":\"update\",\"key\":\"classCode\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"TQCB\"}},{\"operation\":\"update\",\"key\":\"ticker\",\"attributes\":{},\"value\":{\"type\":\"DiffScalarValue\",\"text\":\"SBER\"}}]}},\"attributes\":{}}]}]}"},
        };
    }

    @ParameterizedTest
    @MethodSource("data")
    void serialize(Object o, String json) throws JsonProcessingException {
        Class<?> cls = o.getClass();
        if (o instanceof Test) {
            cls = Test.class;
        }
        assertEquals(json, jsonMapper.writerFor(cls).writeValueAsString(o));
    }

    @ParameterizedTest
    @MethodSource("data")
    void deserialize(Object o, String json) throws JsonProcessingException {
        assertThat(o).usingRecursiveComparison(compConfig).isEqualTo(jsonMapper.readValue(json, o.getClass()));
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

    @Configuration
    static class Config {
        @Bean
        TestSetupModule testModule() {
            return new TestSetupModule()
                    .addParentType(AbstractMessage.class)
                    .addParentType(TestInit.class)
                    .addSubTypes(MapElemNotWrapped.class, MapAttrNotWrapped.class, TypeTest.class, Value.class,
                            ConverterToList.class, TestMessage.class, BeanPropertyInit.class);
        }
    }

    @SuppressWarnings("unchecked")
    static <K, V> Map<K, V> map(Map<K, V> map, Object... keyValues) {
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((K) keyValues[i], (V) keyValues[i + 1]);
        }
        return map;
    }
}