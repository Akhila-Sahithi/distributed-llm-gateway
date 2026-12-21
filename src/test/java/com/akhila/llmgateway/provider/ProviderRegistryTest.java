
package com.akhila.llmgateway.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;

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
        void shouldReturnAllProvidersSupportingModelInPriorityOrder() {
                LlmProvider primaryProvider = mock(LlmProvider.class);
                LlmProvider fallbackProvider = mock(LlmProvider.class);

                when(primaryProvider.resolveModel("shared-model"))
                                .thenReturn("primary-model");
                when(fallbackProvider.resolveModel("shared-model"))
                                .thenReturn("fallback-model");

                ProviderRegistry multiProviderRegistry = new ProviderRegistry(
                                List.of(primaryProvider, fallbackProvider));

                assertEquals(
                                List.of(primaryProvider, fallbackProvider),
                                multiProviderRegistry.getProviders("shared-model"));
        }

        @Test
        void shouldSortProvidersByExplicitPriorityRegardlessOfInputOrder() {
                LlmProvider primaryProvider = new OrderedTestProvider(1, "primary");
                LlmProvider fallbackProvider = new OrderedTestProvider(2, "fallback");

                ProviderRegistry multiProviderRegistry = new ProviderRegistry(
                                List.of(fallbackProvider, primaryProvider));

                assertEquals(
                                List.of(primaryProvider, fallbackProvider),
                                multiProviderRegistry.getProviders("shared-model"));
        }

        @Test
        void shouldRejectUnsupportedModel() {
                assertThrows(
                                IllegalArgumentException.class,
                                () -> registry.getProvider("unknown-model"));
        }

        @Test
        void shouldRejectUnsupportedModelWhenGettingProviders() {
                assertThrows(
                                IllegalArgumentException.class,
                                () -> registry.getProviders("unknown-model"));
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

                ProviderRegistry ambiguousRegistry = new ProviderRegistry(List.of(mockProvider, anotherMockProvider));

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

        private static class OrderedTestProvider implements LlmProvider, Ordered {

                private final int priority;
                private final String name;

                private OrderedTestProvider(int priority, String name) {
                        this.priority = priority;
                        this.name = name;
                }

                @Override
                public int getOrder() {
                        return priority;
                }

                @Override
                public String getProviderName() {
                        return name;
                }

                @Override
                public String resolveModel(String logicalModel) {
                        if (!"shared-model".equals(logicalModel)) {
                                throw new IllegalArgumentException("Unsupported model");
                        }
                        return name + "-model";
                }

                @Override
                public ChatCompletionResponse complete(ChatCompletionRequest request) {
                        throw new UnsupportedOperationException();
                }

                @Override
                public void stream(ChatCompletionRequest request, StreamHandler handler) {
                        throw new UnsupportedOperationException();
                }
        }
}
