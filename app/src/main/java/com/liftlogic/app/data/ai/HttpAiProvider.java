package com.liftlogic.app.data.ai;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

/**
 * The common part of the adapters that call a cloud API over HTTPS: sending
 * the request, reading the streamed answer, stopping it, and the timeouts.
 *
 * Safety rules that hold for every provider:
 * <ul>
 * <li>redirects are not followed, so the key is never sent to another host;</li>
 * <li>the key goes only into the request header, never into a log or a message;</li>
 * <li>error bodies are read up to a small size and only their message is kept.</li>
 * </ul>
 */
public abstract class HttpAiProvider implements AiProvider {

    /** One HTTP request, built by the adapter. */
    protected static final class Spec {
        final String url;
        final Map<String, String> headers = new LinkedHashMap<>();
        final String body;

        Spec(String url, String body) {
            this.url = url;
            this.body = body;
        }

        Spec header(String name, String value) {
            headers.put(name, value);
            return this;
        }
    }

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    /** The longest pause between two pieces of a streamed answer. */
    private static final int READ_TIMEOUT_MS = 45_000;
    /** The longest a whole answer may take. */
    private static final long TOTAL_TIMEOUT_MS = 120_000;
    private static final int MAX_ERROR_BODY = 16_384;
    private static final int MAX_MODELS_BODY = 2_000_000;

    private static final ExecutorService NETWORK = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "liftlogic-ai");
        thread.setDaemon(true);
        return thread;
    });

    protected final String apiKey;
    protected final String baseUrl;
    private final Poster poster;
    private final BooleanSupplier online;
    /** True for addresses the user typed: the host is checked against private networks. */
    private final boolean checkHost;

    protected HttpAiProvider(String apiKey, String baseUrl, Poster poster, BooleanSupplier online, boolean checkHost) {
        this.apiKey = apiKey;
        this.baseUrl = EndpointPolicy.normalize(baseUrl);
        this.poster = poster;
        this.online = online;
        this.checkHost = checkHost;
    }

    protected abstract Spec streamSpec(String model, AiRequest request) throws Exception;

    /** Reads one "data:" payload of the stream; returns the new text or null. */
    protected abstract String parse(String data, StreamParsers.State state) throws Exception;

    protected abstract Spec modelsSpec();

    protected abstract List<String> parseModels(String body) throws Exception;

    /** A running request. Cancelling closes the connection and silences all callbacks. */
    private static final class HttpCall implements Call {
        volatile boolean cancelled;
        volatile HttpURLConnection connection;

        @Override
        public void cancel() {
            cancelled = true;
            HttpURLConnection open = connection;
            if (open != null) {
                NETWORK.execute(open::disconnect);
            }
        }
    }

    @Override
    public Call stream(String model, AiRequest request, Listener listener) {
        HttpCall call = new HttpCall();
        NETWORK.execute(() -> runStream(call, model, request, listener));
        return call;
    }

    private void runStream(HttpCall call, String model, AiRequest request, Listener listener) {
        StreamParsers.State state = new StreamParsers.State();
        long deadline = System.currentTimeMillis() + TOTAL_TIMEOUT_MS;
        try {
            Spec spec = streamSpec(model, request);
            HttpURLConnection connection = open(spec, call);
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                AiError error = status >= 300 && status < 400
                        ? new AiError(AiError.Kind.ENDPOINT_BLOCKED, status, null,
                        "The service answered with a redirect. Redirects are not followed, so the key stays safe.", 0)
                        : ErrorClassifier.classify(type(), status, connection.getHeaderField("retry-after"),
                        readLimited(connection.getErrorStream(), MAX_ERROR_BODY));
                deliverError(call, listener, error, "");
                return;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder data = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    if (call.cancelled) {
                        return;
                    }
                    if (System.currentTimeMillis() > deadline) {
                        throw new SocketTimeoutException("The answer took too long");
                    }
                    if (line.startsWith("data:")) {
                        data.append(data.length() > 0 ? "\n" : "").append(line.substring(5).trim());
                        continue;
                    }
                    if (line.isEmpty() && data.length() > 0) {
                        if (handleEvent(call, listener, data.toString(), state)) {
                            break;
                        }
                        data.setLength(0);
                    }
                }
                if (data.length() > 0 && !call.cancelled) {
                    handleEvent(call, listener, data.toString(), state);
                }
            }
            if (state.error != null) {
                deliverError(call, listener, state.error, state.text.toString());
            } else if (request.connectionTest && state.truncated) {
                // The test only needs proof that the key, model and quota were accepted and tokens were
                // generated; a reasoning model may spend the tiny limit before writing visible text.
                AiResult result = state.toResult(model);
                post(call, () -> listener.onComplete(result));
            } else if (state.text.toString().trim().isEmpty()) {
                // An empty answer that hit the output limit means the model spent the limit on reasoning;
                // sending the same request again would not help, so it is not marked as temporary.
                deliverError(call, listener, state.truncated
                        ? new AiError(AiError.Kind.UNKNOWN, "The model used the whole output limit before writing text")
                        : new AiError(AiError.Kind.PROVIDER, "The AI sent an empty answer"), "");
            } else {
                AiResult result = state.toResult(model);
                post(call, () -> listener.onComplete(result));
            }
        } catch (AiError error) {
            deliverError(call, listener, error, state.text.toString());
        } catch (Exception exception) {
            if (!call.cancelled) {
                deliverError(call, listener, ErrorClassifier.fromException(exception, online.getAsBoolean()),
                        state.text.toString());
            }
        } finally {
            HttpURLConnection connection = call.connection;
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** @return true when the stream is finished */
    private boolean handleEvent(HttpCall call, Listener listener, String data, StreamParsers.State state)
            throws Exception {
        if (data.equals("[DONE]")) {
            return true;
        }
        String delta = parse(data, state);
        if (delta != null) {
            post(call, () -> listener.onText(delta));
        }
        return state.error != null;
    }

    @Override
    public void listModels(ModelsCallback callback) {
        NETWORK.execute(() -> {
            HttpCall call = new HttpCall();
            try {
                HttpURLConnection connection = open(modelsSpec(), call);
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    AiError error = ErrorClassifier.classify(type(), status, connection.getHeaderField("retry-after"),
                            readLimited(connection.getErrorStream(), MAX_ERROR_BODY));
                    poster.post(() -> callback.onError(error));
                    return;
                }
                List<String> models = parseModels(readLimited(connection.getInputStream(), MAX_MODELS_BODY));
                poster.post(() -> callback.onModels(models));
            } catch (AiError error) {
                poster.post(() -> callback.onError(error));
            } catch (Exception exception) {
                AiError error = ErrorClassifier.fromException(exception, online.getAsBoolean());
                poster.post(() -> callback.onError(error));
            } finally {
                if (call.connection != null) {
                    call.connection.disconnect();
                }
            }
        });
    }

    private HttpURLConnection open(Spec spec, HttpCall call) throws Exception {
        URL url = new URL(spec.url);
        if (!"https".equals(url.getProtocol())) {
            throw new AiError(AiError.Kind.ENDPOINT_BLOCKED, "Only https:// addresses are used");
        }
        if (checkHost) {
            EndpointPolicy.checkResolved(url.getHost());
        }
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        call.connection = connection;
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setUseCaches(false);
        for (Map.Entry<String, String> header : spec.headers.entrySet()) {
            connection.setRequestProperty(header.getKey(), header.getValue());
        }
        if (spec.body != null) {
            byte[] body = spec.body.getBytes(StandardCharsets.UTF_8);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "text/event-stream");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
        } else {
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
        }
        return connection;
    }

    private void deliverError(HttpCall call, Listener listener, AiError error, String partial) {
        post(call, () -> listener.onError(error, partial));
    }

    /** Posts to the main thread, and drops the callback when the call was stopped in the meantime. */
    private void post(HttpCall call, Runnable task) {
        if (call.cancelled) {
            return;
        }
        poster.post(() -> {
            if (!call.cancelled) {
                task.run();
            }
        });
    }

    private static String readLimited(InputStream stream, int limit) {
        if (stream == null) {
            return "";
        }
        try (InputStream in = stream) {
            byte[] buffer = new byte[4096];
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int read;
            while ((read = in.read(buffer)) != -1 && out.size() < limit) {
                out.write(buffer, 0, Math.min(read, limit - out.size()));
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception unreadable) {
            return "";
        }
    }
}
