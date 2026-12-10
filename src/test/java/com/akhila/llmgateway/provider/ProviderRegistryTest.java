package com.akhila.llmgateway.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProviderRegistryTest {

    private MockProvider mockProvider;
    private ProviderRegistry registry;

    @BeforeEach
    void setUp() {
        mockProvider = new MockProvider();
        registry = new ProviderRegistry(List.of(mockProvider));
    }

    @Test
    void shouldReturnProviderForSupportedModel() {
        LlmProvider provider = registry.getProvider("mock-model");

        assertEquals(mockProvider, provider);
    }

    @Test
    void shouldRejectUnsupportedModel() {
        assertThrows(
                IllegalArgumentException.class,
                () -> registry.getProvider("unknown-model"));
    }

    @Test
    void shouldRejectNullModel() {
        assertThrows(
                NullPointerException.class,
                () -> registry.getProvider(null));
    }

    @Test
    void shouldRejectAmbiguousModelMapping() {
        LlmProvider anotherMockProvider = new MockProvider();

        ProviderRegistry ambiguousRegistry = new ProviderRegistry(
                List.of(mockProvider, anotherMockProvider));

        assertThrows(
                IllegalStateException.class,
                () -> ambiguousRegistry.getProvider("mock-model"));
    }

    @Test
    void shouldRejectProviderReturningNullModelMapping() {
        LlmProvider nullMappingProvider = mock(LlmProvider.class);

        when(nullMappingProvider.resolveModel("test-model"))
                .thenReturn(null);

        ProviderRegistry nullMappingRegistry = new ProviderRegistry(List.of(nullMappingProvider));

        assertThrows(
                IllegalArgumentException.class,
                () -> nullMappingRegistry.getProvider("test-model"));
    }
}