package cn.gdeiassistant.core.capability.ai;

import cn.gdeiassistant.common.config.application.OutboundIntegrationProperties;
import cn.gdeiassistant.common.exception.ProviderException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AiRoutingTest {
    static AiProperties.Endpoint endpoint(String id, AiProperties.Region region, AiProtocol protocol) {
        var endpoint=new AiProperties.Endpoint();endpoint.setId(id);endpoint.setRegion(region);
        endpoint.setAccessMode(AiProperties.AccessMode.DIRECT);endpoint.setProtocol(protocol);
        endpoint.setBaseUrl("https://synthetic.invalid/v1");endpoint.setApiKey("synthetic-only");
        endpoint.setRoutes(Map.of("ocr",List.of("vision-one","vision-two")));return endpoint;
    }
    @Test void deployedConfigurationBindsAndDefaultsToMainlandWithoutCredentials() throws Exception {
        var environment=new StandardEnvironment();
        new YamlPropertySourceLoader().load("application",new ClassPathResource("application.yml"))
                .forEach(source->environment.getPropertySources().addLast(source));
        var settings=Binder.get(environment).bind("api.ai",AiProperties.class).get();
        settings.validate();assertEquals(AiProperties.Region.MAINLAND,settings.getRegion());
        assertEquals(19,settings.getEndpoints().size());
        assertTrue(settings.isAutoUpdate());
        assertTrue(settings.isRegionRestrictionEnabled());
        assertTrue(settings.getEndpoints().stream().allMatch(endpoint -> !endpoint.getAutomaticRoutes().isEmpty()));
        assertEquals("gemini-flash-latest", settings.getEndpoints().stream().filter(endpoint -> endpoint.getId().equals("gemini")).findFirst().orElseThrow().getAutomaticRoutes().get("chat").get(0).getAlias());
        var code=settings.getEndpoints().stream().filter(e->e.getId().equals("opencode-claude")).findFirst().orElseThrow();
        assertEquals(AiProperties.AccessMode.AGGREGATOR,code.getAccessMode());
        assertEquals(AiProperties.Authentication.BEARER,code.getAuthentication());
        // Only translation pins a model: it runs unattended and must stay on the free one.
        assertTrue(settings.getEndpoints().stream().flatMap(endpoint -> endpoint.getRoutes().entrySet().stream())
                .filter(route -> !route.getKey().equals("translate")).allMatch(route -> route.getValue().isEmpty()));
    }
    @Test void defaultOpenCodeRulesSelectCurrentFamiliesWithoutCrossingNativeProtocols() throws Exception {
        var environment = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
                .forEach(source -> environment.getPropertySources().addLast(source));
        var settings = Binder.get(environment).bind("api.ai", AiProperties.class).get();
        settings.setRegion(AiProperties.Region.OVERSEAS);
        settings.getEndpoints().forEach(endpoint -> {
            boolean isOpenCode = endpoint.getId().startsWith("opencode-");
            endpoint.setApiKey(isOpenCode ? "synthetic-only" : "");
            if (isOpenCode) {
                endpoint.setEnabled(true);
            }
        });
        settings.validate();
        var registry = new AiProviderRegistry(settings, new OutboundIntegrationProperties());
        var server = MockRestServiceServer.bindTo(registry.http()).build();
        for (int i = 0; i < 4; i++) server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://opencode.ai/inference/v1/models"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                        {"data":[{"id":"gpt-6-sol"},{"id":"gpt-6.1-sol"},{"id":"claude-sonnet-5-5"},
                        {"id":"gemini-3.8-flash"},{"id":"deepseek-v4.1-flash"},{"id":"glm-5.3"},
                        {"id":"claude-opus-5-5"},{"id":"gpt-7-codex"},{"id":"test"}]}
                        """, org.springframework.http.MediaType.APPLICATION_JSON));
        for (int i = 0; i < 4; i++) server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.anything())
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                        {"data":[{"id":"gpt-6.1-sol"},{"id":"claude-sonnet-5-5"},
                        {"id":"gemini-3.8-flash"},{"id":"deepseek-v4-flash"},{"id":"glm-5.3"}]}
                        """, org.springframework.http.MediaType.APPLICATION_JSON));
        registry.refreshModels();
        assertEquals(List.of("opencode-openai/gpt-6.1-sol", "opencode-claude/claude-sonnet-5-5",
                "opencode-chat/deepseek-v4.1-flash", "opencode-chat/glm-5.3", "opencode-gemini/gemini-3.8-flash"),
                registry.providers("chat").stream().map(provider -> provider.providerName()).toList());
        assertEquals(4, registry.providers("ocr", true).size());
        registry.refreshModels();
        assertEquals(3, registry.providers("ocr", true).size()); // V4.0 Flash must not be assumed to support images.
        server.verify();
    }
    @Test void regionPolicyFiltersBeforeNetworkAndDirectCallsAlsoFailClosed() {
        var settings=new AiProperties();
        var mainland=endpoint("china",AiProperties.Region.MAINLAND,AiProtocol.OPENAI_CHAT);
        var overseas=endpoint("global",AiProperties.Region.OVERSEAS,AiProtocol.ANTHROPIC);
        overseas.setAccessMode(AiProperties.AccessMode.AGGREGATOR);
        settings.setEndpoints(List.of(mainland,overseas));settings.validate();
        var registry=new AiProviderRegistry(settings,new OutboundIntegrationProperties());
        assertEquals(List.of("china/vision-one","china/vision-two"),registry.providers("ocr").stream().map(p->p.providerName()).toList());
        var http=new RestTemplate();var server=MockRestServiceServer.bindTo(http).build();
        var blocked=new AiModelProvider(settings,overseas,"vision-one",http);
        assertFalse(blocked.isConfigured());
        assertThrows(ProviderException.class,()->blocked.execute(AiRequest.image("digits", "image/png", "private-image")));
        server.verify();
        settings.setRegion(AiProperties.Region.OVERSEAS);
        assertEquals(List.of("global/vision-one","global/vision-two"),registry.providers("ocr").stream().map(p->p.providerName()).toList());
        mainland.setApiKey("");settings.setRegion(AiProperties.Region.MAINLAND);assertTrue(registry.providers("ocr").isEmpty());
    }
    @Test void disablingRegionRestrictionAllowsBothRegionsAndDirectCallsButStillRequiresCredentials() throws Exception {
        var settings = new AiProperties();
        var mainland = endpoint("china", AiProperties.Region.MAINLAND, AiProtocol.OPENAI_CHAT);
        var overseas = endpoint("global", AiProperties.Region.OVERSEAS, AiProtocol.ANTHROPIC);
        var unconfigured = endpoint("no-key", AiProperties.Region.OVERSEAS, AiProtocol.OPENAI_CHAT);
        unconfigured.setApiKey(""); settings.setEndpoints(List.of(mainland, overseas, unconfigured)); settings.validate();
        var registry = new AiProviderRegistry(settings, new OutboundIntegrationProperties());
        var server = MockRestServiceServer.bindTo(registry.http()).build();
        var provider = new AiModelProvider(settings, overseas, "vision-one", registry.http());
        assertThrows(ProviderException.class, () -> provider.execute(AiRequest.text("question")));
        settings.setRegionRestrictionEnabled(false);
        assertEquals(List.of("china/vision-one", "china/vision-two", "global/vision-one", "global/vision-two"),
                registry.providers("ocr").stream().map(p -> p.providerName()).toList());
        assertTrue(provider.isConfigured());
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://synthetic.invalid/v1/messages"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                        "{\"content\":[{\"type\":\"text\",\"text\":\"answer\"}]}", org.springframework.http.MediaType.APPLICATION_JSON));
        assertEquals("answer", provider.execute(AiRequest.text("question")));
        assertFalse(new AiModelProvider(settings, unconfigured, "vision-one", registry.http()).isConfigured());
        settings.setRegionRestrictionEnabled(true);
        assertFalse(provider.isConfigured());
        assertThrows(ProviderException.class, () -> provider.execute(AiRequest.text("question")));
        assertEquals(List.of("china/vision-one", "china/vision-two"),
                registry.providers("ocr").stream().map(p -> p.providerName()).toList());
        server.verify();
    }
    @Test void invalidOrAmbiguousConfigCannotStart() {
        for(String url:List.of("http://synthetic.invalid","https://user:secret@synthetic.invalid","https://synthetic.invalid?key=secret","https://synthetic.invalid#fragment","https://synthetic.invalid/../v1")) {
            var settings=new AiProperties();var endpoint=endpoint("a",AiProperties.Region.MAINLAND,AiProtocol.GEMINI);
            endpoint.setBaseUrl(url);settings.setEndpoints(List.of(endpoint));assertThrows(IllegalArgumentException.class,settings::validate);
        }
        for(String model:List.of("../vision","vision?key=value","vision#fragment","vision/")) {
            var settings=new AiProperties();var endpoint=endpoint("a",AiProperties.Region.MAINLAND,AiProtocol.GEMINI);
            endpoint.setRoutes(Map.of("ocr",List.of(model)));settings.setEndpoints(List.of(endpoint));assertThrows(IllegalArgumentException.class,settings::validate);
        }
        var settings=new AiProperties();var endpoint=endpoint("a",AiProperties.Region.MAINLAND,AiProtocol.GEMINI);
        settings.setEndpoints(List.of(endpoint,endpoint));assertThrows(IllegalArgumentException.class,settings::validate);
        settings.setEndpoints(List.of(endpoint));endpoint.setRegion(null);assertThrows(IllegalArgumentException.class,settings::validate);
        endpoint.setRegion(AiProperties.Region.MAINLAND);endpoint.setPriority(-1);assertThrows(IllegalArgumentException.class,settings::validate);
        endpoint.setPriority(0);endpoint.setRoutes(Map.of("ocr",List.of("vision","vision")));assertThrows(IllegalArgumentException.class,settings::validate);
        endpoint.setId("Invalid ID");assertThrows(IllegalArgumentException.class,settings::validate);
    }
    @Test void productionHttpTransportDisablesRedirectsBeforeAnyNetworkCall() throws Exception {
        var registry=new AiProviderRegistry(new AiProperties(),new OutboundIntegrationProperties());
        var request=registry.http().getRequestFactory().createRequest(java.net.URI.create("https://synthetic.invalid/"),org.springframework.http.HttpMethod.GET);
        var connection=(java.net.HttpURLConnection)org.springframework.test.util.ReflectionTestUtils.getField(request,"connection");
        assertNotNull(connection);assertFalse(connection.getInstanceFollowRedirects());connection.disconnect();
    }

    @Test void singleOpenCodeApiKeyOnlyEnablesFreeOpencodeChatWithoutPaidSubEndpoints() throws Exception {
        var environment = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
                .forEach(source -> environment.getPropertySources().addLast(source));
        var settings = Binder.get(environment).bind("api.ai", AiProperties.class).get();
        settings.setRegion(AiProperties.Region.OVERSEAS);
        settings.getEndpoints().forEach(endpoint ->
                endpoint.setApiKey(endpoint.getId().startsWith("opencode-") ? "single-opencode-key" : ""));
        settings.validate();

        List<AiProperties.Endpoint> active = settings.getEndpoints().stream()
                .filter(settings::permits)
                .filter(AiProperties.Endpoint::isConfigured)
                .toList();
        assertEquals(List.of("opencode-chat"), active.stream().map(AiProperties.Endpoint::getId).toList());
    }

    @Test void onlyTheFreeTranslationModelIsConfiguredByDefaultForTranslation() throws Exception {
        var environment = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
                .forEach(source -> environment.getPropertySources().addLast(source));
        var settings = Binder.get(environment).bind("api.ai", AiProperties.class).get();
        settings.setRegionRestrictionEnabled(false);
        settings.getEndpoints().forEach(endpoint -> endpoint.setApiKey("synthetic-key"));

        var bindings = new AiProviderRegistry(settings, new OutboundIntegrationProperties()).bindings("translate", false);
        assertEquals(List.of("siliconflow/tencent/Hunyuan-MT-7B"),
                bindings.stream().map(binding -> binding.vendor().getId() + "/" + binding.model()).toList());
    }

    @Test void routePoliciesModelBindingsDisableModelsAndDisableThinkingWorkAcrossLayers() {
        var settings = new AiProperties();
        var doubao = endpoint("doubao", AiProperties.Region.MAINLAND, AiProtocol.OPENAI_CHAT);
        doubao.setRoutes(Map.of("chat", List.of("model-a", "model-b"), "ocr", List.of("model-a", "model-b"),
                "translate", List.of("model-a")));
        doubao.setDisabledModels(Set.of("model-b"));
        var gemini = endpoint("gemini", AiProperties.Region.OVERSEAS, AiProtocol.GEMINI);
        gemini.setRoutes(Map.of("chat", List.of("gemini-flash-latest")));
        settings.setRegionRestrictionEnabled(false); // gemini has no translate queue, and chat models never stand in for one

        settings.setEndpoints(List.of(doubao, gemini));
        settings.validate();

        var registry = new AiProviderRegistry(settings, new OutboundIntegrationProperties());
        List<AiProperties.ModelBinding> ocrBindings = registry.bindings("ocr", false);
        assertEquals(1, ocrBindings.size());
        assertEquals("model-a", ocrBindings.get(0).model());
        assertEquals(6000L, ocrBindings.get(0).policy().getTimeoutMs());
        assertEquals(AiProperties.ThinkingMode.DISABLED, ocrBindings.get(0).policy().getThinking());

        List<AiProperties.ModelBinding> translateBindings = registry.bindings("translate", false);
        assertEquals(1, translateBindings.size());
        assertEquals("model-a", translateBindings.get(0).model());
        assertEquals(25000L, translateBindings.get(0).policy().getTimeoutMs());
        assertEquals(AiProperties.ThinkingMode.DISABLED, translateBindings.get(0).policy().getThinking());

        var ocrDoubaoBody = AiProtocol.OPENAI_CHAT.request("model-a", AiRequest.text("hi"), doubao, AiProperties.ThinkingMode.DISABLED);
        assertEquals("disabled", ocrDoubaoBody.getJSONObject("thinking").getString("type"));
        assertEquals("hi", ocrDoubaoBody.getJSONArray("messages").getJSONObject(0).get("content"));
        var siliconflow = endpoint("siliconflow", AiProperties.Region.MAINLAND, AiProtocol.OPENAI_CHAT);
        assertEquals(false, AiProtocol.OPENAI_CHAT.request("Qwen/Qwen3-8B", AiRequest.text("hi"), siliconflow,
                AiProperties.ThinkingMode.DISABLED).get("enable_thinking"));
        assertFalse(AiProtocol.OPENAI_CHAT.request("tencent/Hunyuan-MT-7B", AiRequest.text("hi"), siliconflow,
                AiProperties.ThinkingMode.DISABLED).containsKey("enable_thinking"));
        var geminiBody = AiProtocol.GEMINI.request("gemini-flash-latest", AiRequest.text("hi"), gemini, AiProperties.ThinkingMode.DISABLED);
        assertEquals(0, geminiBody.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getIntValue("thinkingBudget"));
    }

}
