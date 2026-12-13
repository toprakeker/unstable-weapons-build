package com.toprakeker.unstableweapons.common.settings;

/** How a platform answers a command source: green for success, red for errors, plain for listings. */
public interface Feedback<S> {

    void ok(S source, String message);

    void fail(S source, String message);

    void info(S source, String message);
}
