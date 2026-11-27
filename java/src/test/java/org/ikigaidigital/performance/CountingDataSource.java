package org.ikigaidigital.performance;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * DataSource wrapper that counts the SQL statements created on its connections.
 * Built on JDK proxies, so it needs no extra dependency.
 */
class CountingDataSource {

    private final AtomicInteger statements = new AtomicInteger();
    private final DataSource proxy;

    CountingDataSource(DataSource delegate) {
        this.proxy = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {DataSource.class},
            (target, method, args) -> {
                Object result = invoke(delegate, method, args);
                return "getConnection".equals(method.getName()) ? countingConnection((Connection) result) : result;
            });
    }

    DataSource dataSource() {
        return proxy;
    }

    int statementCount() {
        return statements.get();
    }

    void reset() {
        statements.set(0);
    }

    private Connection countingConnection(Connection connection) {
        return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Connection.class},
            (target, method, args) -> {
                if (method.getName().equals("createStatement") || method.getName().equals("prepareStatement")) {
                    statements.incrementAndGet();
                }
                return invoke(connection, method, args);
            });
    }

    private static Object invoke(Object target, java.lang.reflect.Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
