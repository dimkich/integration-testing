package io.github.dimkich.integration.testing.web.client;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.lang.NonNull;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.function.SingletonSupplier;

import java.io.IOException;
import java.net.URI;
import java.util.function.Supplier;

/**
 * Creates the {@link MockMvc}-backed request factory on the first request instead of at bean
 * creation time.
 * <p>
 * A {@code RestTemplate} is often created while the context is still initializing. Resolving
 * {@link MockMvc} at that moment initializes its {@code DispatcherServlet}, which in turn creates
 * {@code RequestMappingHandlerAdapter}. That adapter may depend on beans that are still in
 * creation, for example {@code applicationTaskExecutor}, and the whole context fails with a
 * circular reference. Early initialization also leaves MVC infrastructure with incomplete message
 * converters, so OpenAPI clients receive responses without a usable content type. Deferring the
 * lookup until the first request avoids both problems.
 */
public class LazyMockMvcClientHttpRequestFactory implements ClientHttpRequestFactory, BeanFactoryAware {
    private Supplier<MockMvc> mockMvc;
    private final Supplier<ClientHttpRequestFactory> delegate =
            SingletonSupplier.of(() -> new MockMvcClientHttpRequestMultipartFactory(resolveMockMvc()));

    /**
     * Creates a factory that resolves {@link MockMvc} through the given supplier on first use.
     *
     * @param mockMvc supplier of the test {@code MockMvc}
     */
    public LazyMockMvcClientHttpRequestFactory(Supplier<MockMvc> mockMvc) {
        this.mockMvc = mockMvc;
    }

    /**
     * Creates a factory that resolves {@link MockMvc} from the owning bean factory on first use.
     */
    public LazyMockMvcClientHttpRequestFactory() {
    }

    @Override
    public void setBeanFactory(@NonNull BeanFactory beanFactory) throws BeansException {
        this.mockMvc = () -> beanFactory.getBean(MockMvc.class);
    }

    @Override
    @NonNull
    public ClientHttpRequest createRequest(@NonNull URI uri, @NonNull HttpMethod httpMethod) throws IOException {
        return delegate.get().createRequest(uri, httpMethod);
    }

    private MockMvc resolveMockMvc() {
        MockMvc mvc = mockMvc.get();
        if (mvc == null) {
            throw new IllegalStateException(
                    "MockMvc bean is required in the MOCK web environment; add @AutoConfigureMockMvc");
        }
        return mvc;
    }
}
