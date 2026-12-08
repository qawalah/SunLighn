package dev.qawalah.sunlighn;

import android.content.Context;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;


import static org.junit.Assert.*;

/** 5.17: with no key of its own the app asks Claude through SunWhere's server, with the account's token. */
@RunWith(RobolectricTestRunner.class)
public class ClaudeViaServerTest {
    @Test public void noKeyGoesThroughTheServer() throws Exception {
        StubServer srv = new StubServer().on("POST /api/claude/v1/messages", 200, "{\"id\":\"msg_1\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"claude-opus-5-5\","
                + "\"content\":[{\"type\":\"text\",\"text\":\"hello\"}],\"stop_reason\":\"end_turn\",\"stop_sequence\":null,"
                + "\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}");
        try {
            Context c = RuntimeEnvironment.getApplication();
            c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().clear()
                    .putString("social_base", srv.url())
                    .putString("social_token", "tok-123").commit();
            String key = Covers.key(c, Covers.CLAUDE);
            assertTrue("no key of its own: the server", Covers.viaServer(key));
            AnthropicClient client = Covers.client(key);
            Message m = client.messages().create(MessageCreateParams.builder().model(Covers.CLAUDE_MODEL).maxTokens(10L)
                    .addUserMessage("hi").build());
            client.close();
            StringBuilder t = new StringBuilder();
            m.content().forEach(cb -> cb.text().ifPresent(x -> t.append(x.text())));
            assertEquals("hello", t.toString());
            assertTrue(srv.saw("POST /api/claude/v1/messages"));
            String h = srv.heads.get(0).toLowerCase();
            assertTrue("the account's token: " + h, h.contains("authorization: bearer tok-123"));
            assertFalse("no real key leaves the phone", h.contains("sk-ant"));

            c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE).edit().putString("claude_key", "sk-ant-api03-mine").commit();
            assertEquals("your own key wins", "sk-ant-api03-mine", Covers.key(c, Covers.CLAUDE));
        } finally {
            srv.stop();
        }
    }
}
