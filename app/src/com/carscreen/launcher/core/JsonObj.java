package com.carscreen.launcher.core;

/**
 * Builds one JSON object in insertion order. Values: String, Number, Boolean, null, JsonObj, or an
 * Iterable / Object[] of those. Non-finite numbers become null (JSON has no NaN). JsonLite reads JSON;
 * this writes it, so the remote's snapshot needs no Android org.json.
 */
public final class JsonObj {
    private final StringBuilder b = new StringBuilder("{");
    private boolean empty = true;

    public JsonObj put(String key, Object value) {
        if (!empty) {
            b.append(',');
        }
        empty = false;
        b.append(Router.jsonString(key)).append(':');
        value(b, value);
        return this;
    }

    @Override
    public String toString() {
        return b.toString() + "}";
    }

    static void value(StringBuilder b, Object v) {
        if (v == null) {
            b.append("null");
        } else if (v instanceof String) {
            b.append(Router.jsonString((String) v));
        } else if (v instanceof Boolean) {
            b.append(v.toString());
        } else if (v instanceof Double || v instanceof Float) {
            double d = ((Number) v).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                b.append("null");
            } else if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                b.append((long) d);
            } else {
                b.append(d);
            }
        } else if (v instanceof Number) {
            b.append(v.toString());
        } else if (v instanceof JsonObj) {
            b.append(v.toString());
        } else if (v instanceof Iterable || v instanceof Object[]) {
            Iterable<?> it = v instanceof Object[] ? java.util.Arrays.asList((Object[]) v) : (Iterable<?>) v;
            b.append('[');
            boolean first = true;
            for (Object o : it) {
                if (!first) {
                    b.append(',');
                }
                first = false;
                value(b, o);
            }
            b.append(']');
        } else {
            b.append(Router.jsonString(v.toString()));
        }
    }
}
