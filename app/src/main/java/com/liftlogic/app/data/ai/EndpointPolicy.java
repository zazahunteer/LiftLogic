package com.liftlogic.app.data.ai;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.Locale;

/**
 * Decides whether a custom AI endpoint may be used.
 *
 * LiftLogic has no backend server of its own, so the request goes straight
 * from the phone to the address the user typed, together with the user's key
 * and training data. The rules protect against sending them somewhere by
 * mistake or reaching into the local network (the phone-side form of SSRF):
 * <ul>
 * <li>only https:// (the key and data are encrypted on the way);</li>
 * <li>no user name or password inside the address;</li>
 * <li>no localhost, .local / .internal / .lan names, and no private, loopback,
 *     link-local, carrier-grade NAT or multicast IP addresses - checked again
 *     after the name is resolved, right before connecting;</li>
 * <li>redirects are never followed (see {@link HttpAiProvider}), so a server
 *     can not forward the key to another host.</li>
 * </ul>
 */
public final class EndpointPolicy {

    private EndpointPolicy() {
    }

    /**
     * Checks the text of the address, without the network.
     *
     * @return null when the address is allowed, else the reason in plain words
     */
    public static String validate(String baseUrl) {
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            return "Enter the address of the API, for example https://api.example.com/v1";
        }
        URI uri;
        try {
            uri = new URI(baseUrl.trim());
        } catch (Exception wrong) {
            return "This is not a valid web address.";
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            return "Only https:// addresses are allowed, so the key and your data are encrypted.";
        }
        if (uri.getRawUserInfo() != null) {
            return "Do not put a user name or password in the address. Use the API key field.";
        }
        if (uri.getQuery() != null || uri.getFragment() != null) {
            return "Enter the base address only, without ? or # parts.";
        }
        String host = uri.getHost();
        if (host == null || host.isEmpty()) {
            return "The address has no host name.";
        }
        String lower = host.toLowerCase(Locale.US);
        if (lower.equals("localhost") || lower.endsWith(".localhost") || lower.endsWith(".local")
                || lower.endsWith(".internal") || lower.endsWith(".lan") || lower.endsWith(".home.arpa")
                || !lower.contains(".") && !lower.contains(":")) {
            return "Addresses of the local network are not allowed.";
        }
        if (isIpLiteral(lower) && isPrivateLiteral(lower)) {
            return "Addresses of the local network are not allowed.";
        }
        return null;
    }

    /** The address without a trailing slash, so paths can be added. */
    public static String normalize(String baseUrl) {
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    /**
     * Resolves the host and refuses it when any of its addresses is private.
     * Runs on a background thread right before the request.
     */
    public static void checkResolved(String host) throws AiError {
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (Exception unknownHost) {
            return; // The request itself will fail with a clear network error.
        }
        for (InetAddress address : addresses) {
            if (isPrivate(address)) {
                throw new AiError(AiError.Kind.ENDPOINT_BLOCKED, 0, null,
                        "The host name points into a private network, so it is not used.", 0);
            }
        }
    }

    static boolean isPrivate(InetAddress address) {
        if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || address.isAnyLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet6Address) {
            // fc00::/7 unique local addresses.
            return (bytes[0] & 0xFE) == 0xFC;
        }
        int first = bytes[0] & 0xFF;
        int second = bytes[1] & 0xFF;
        return first == 0                                     // 0.0.0.0/8
                || first == 100 && second >= 64 && second <= 127  // 100.64.0.0/10 carrier-grade NAT
                || first == 198 && (second == 18 || second == 19); // 198.18.0.0/15 test networks
    }

    private static boolean isIpLiteral(String host) {
        return host.matches("[0-9.]+") || host.startsWith("[") || host.contains(":");
    }

    private static boolean isPrivateLiteral(String host) {
        try {
            // A literal is parsed without any DNS lookup.
            return isPrivate(InetAddress.getByName(host.replace("[", "").replace("]", "")));
        } catch (Exception wrong) {
            return true;
        }
    }
}
