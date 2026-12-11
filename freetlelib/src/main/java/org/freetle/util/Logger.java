 /*
  * Copyright 2010-2013 Lucas Bruand
  *
  * Licensed under the Apache License, Version 2.0 (the "License");
  * you may not use this file except in compliance with the License.
  * You may obtain a copy of the License at
  *
  *     http://www.apache.org/licenses/LICENSE-2.0
  *
  * Unless required by applicable law or agreed to in writing, software
  * distributed under the License is distributed on an "AS IS" BASIS,
  * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  * See the License for the specific language governing permissions and
  * limitations under the License.
  */
package org.freetle.util;

import java.util.Objects;
import java.util.function.Supplier;

import org.slf4j.LoggerFactory;
import org.slf4j.spi.LocationAwareLogger;

/**
 * A thin wrapper for SLF4J whose messages are only built when their level is enabled.
 * When the underlying logger is location-aware, the messages are prefixed with a location information.
 */
public final class Logger {
    private static final String WRAPPER_CLASS_NAME = Logger.class.getName();

    private final org.slf4j.Logger slf4jLogger;
    private final LocationAwareLogger locationAwareLogger;
    private final String locationInfo;

    private Logger(org.slf4j.Logger slf4jLogger, String locationInfo) {
        this.slf4jLogger = slf4jLogger;
        this.locationAwareLogger = slf4jLogger instanceof LocationAwareLogger l ? l : null;
        this.locationInfo = locationInfo;
    }

    /** A logger named after {@code clazz}. */
    public static Logger of(Class<?> clazz, String locationInfo) {
        Objects.requireNonNull(clazz, "clazz must not be null!");
        return new Logger(LoggerFactory.getLogger(clazz), locationInfo);
    }

    /** A logger with the given name. */
    public static Logger of(String name, String locationInfo) {
        Objects.requireNonNull(name, "loggerName must not be null!");
        return new Logger(LoggerFactory.getLogger(name), locationInfo);
    }

    /** The name of this logger. */
    public String name() {
        return slf4jLogger.getName();
    }

    public void error(Supplier<String> msg) {
        error(msg, null);
    }

    public void error(Supplier<String> msg, Throwable t) {
        if (slf4jLogger.isErrorEnabled()) {
            log(LocationAwareLogger.ERROR_INT, msg.get(), t);
        }
    }

    public void warn(Supplier<String> msg) {
        warn(msg, null);
    }

    public void warn(Supplier<String> msg, Throwable t) {
        if (slf4jLogger.isWarnEnabled()) {
            log(LocationAwareLogger.WARN_INT, msg.get(), t);
        }
    }

    public void info(Supplier<String> msg) {
        info(msg, null);
    }

    public void info(Supplier<String> msg, Throwable t) {
        if (slf4jLogger.isInfoEnabled()) {
            log(LocationAwareLogger.INFO_INT, msg.get(), t);
        }
    }

    /** Logs a constant message at INFO level. */
    public void info(String msg) {
        info(() -> msg, null);
    }

    public void debug(Supplier<String> msg) {
        debug(msg, null);
    }

    public void debug(Supplier<String> msg, Throwable t) {
        if (slf4jLogger.isDebugEnabled()) {
            log(LocationAwareLogger.DEBUG_INT, msg.get(), t);
        }
    }

    public void trace(Supplier<String> msg) {
        trace(msg, null);
    }

    public void trace(Supplier<String> msg, Throwable t) {
        if (slf4jLogger.isTraceEnabled()) {
            log(LocationAwareLogger.TRACE_INT, msg.get(), t);
        }
    }

    private void log(int level, String msg, Throwable throwable) {
        if (locationAwareLogger != null) {
            locationAwareLogger.log(null, WRAPPER_CLASS_NAME, level, " (" + locationInfo + ") " + msg, null, throwable);
            return;
        }
        switch (level) {
            case LocationAwareLogger.ERROR_INT -> slf4jLogger.error(msg, throwable);
            case LocationAwareLogger.WARN_INT -> slf4jLogger.warn(msg, throwable);
            case LocationAwareLogger.INFO_INT -> slf4jLogger.info(msg, throwable);
            case LocationAwareLogger.DEBUG_INT -> slf4jLogger.debug(msg, throwable);
            default -> slf4jLogger.trace(msg, throwable);
        }
    }
}
