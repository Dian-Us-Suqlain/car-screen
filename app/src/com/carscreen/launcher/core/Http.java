package com.carscreen.launcher.core;

import java.util.Collections;
import java.util.Map;

/** The request a {@link HttpServer} hands to its {@link Handler}. */
public final class Http {

    private Http() {
    }

    public interface Handler {
        Router.Response handle(Request r);
    }

    public static final class Request {
        public final String method;
        /** Path and query as sent, e.g. "/api/icon?id=maps". */
        public final String target;
        public final String path;
        public final Map<String, String> query;
        /** Header names lower-cased. */
        public final Map<String, String> headers;
        public final String body;

        public Request(String method, String target, Map<String, String> headers, String body) {
            this.method = method;
            this.target = target;
            int q = target.indexOf('?');
            this.path = q >= 0 ? target.substring(0, q) : target;
            this.query = Collections.unmodifiableMap(Router.parseQuery(q >= 0 ? target.substring(q + 1) : ""));
            this.headers = Collections.unmodifiableMap(headers);
            this.body = body == null ? "" : body;
        }

        public String header(String name) {
            return headers.get(name.toLowerCase(java.util.Locale.ROOT));
        }

        public String param(String name) {
            return query.get(name);
        }
    }
}
