package com.liftlogic.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * Custom endpoints: only public HTTPS addresses are accepted.
 */
public class EndpointPolicyTest {

    @Test
    public void publicHttpsIsAllowed() {
        assertNull(EndpointPolicy.validate("https://api.example.com/v1"));
        assertNull(EndpointPolicy.validate("https://openrouter.ai/api/v1/"));
    }

    @Test
    public void everythingElseIsRefused() {
        assertNotNull(EndpointPolicy.validate("http://api.example.com/v1"));
        assertNotNull(EndpointPolicy.validate("ftp://api.example.com"));
        assertNotNull(EndpointPolicy.validate("https://localhost:8080/v1"));
        assertNotNull(EndpointPolicy.validate("https://127.0.0.1/v1"));
        assertNotNull(EndpointPolicy.validate("https://10.0.0.5/v1"));
        assertNotNull(EndpointPolicy.validate("https://192.168.1.20/v1"));
        assertNotNull(EndpointPolicy.validate("https://172.16.0.1/v1"));
        assertNotNull(EndpointPolicy.validate("https://169.254.169.254/latest"));
        assertNotNull(EndpointPolicy.validate("https://100.64.1.1/v1"));
        assertNotNull(EndpointPolicy.validate("https://[::1]/v1"));
        assertNotNull(EndpointPolicy.validate("https://[fd00::1]/v1"));
        assertNotNull(EndpointPolicy.validate("https://printer.local/v1"));
        assertNotNull(EndpointPolicy.validate("https://intranet/v1"));
        assertNotNull(EndpointPolicy.validate("https://user:pass@api.example.com/v1"));
        assertNotNull(EndpointPolicy.validate("https://api.example.com/v1?key=abc"));
        assertNotNull(EndpointPolicy.validate(""));
    }

    @Test
    public void normalizeDropsTrailingSlashes() {
        assertEquals("https://api.example.com/v1", EndpointPolicy.normalize(" https://api.example.com/v1// "));
    }
}
