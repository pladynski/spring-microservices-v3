package com.in28minutes.microservices.currencyconversionservice;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.hypertube.sdk.InvocationContext;
import com.hypertube.sdk.RuntimeBridge;

/**
 * Conversion-side exchange client. Public method name and return type are
 * unchanged so {@link CurrencyConversionController} keeps compiling; internals
 * call the remote exchange node's Graftcode facade
 * ({@code CurrencyExchangeFacade}) over WebSocket — the same topology as
 * Feign {@code currency-exchange} on localhost. Exchange DB lives only on that
 * node.
 */
@Component
public class CurrencyExchangeProxy {

	private static final String FACADE = "com.in28minutes.microservices.currencyexchangeservice.CurrencyExchangeFacade";

	private final Logger log = LoggerFactory.getLogger(CurrencyExchangeProxy.class);

	private final String exchangeGraftHost;
	private volatile InvocationContext facade;

	public CurrencyExchangeProxy(
			@Value("${currency.exchange.graft.host:ws://localhost:19480/ws}") String exchangeGraftHost) {
		this.exchangeGraftHost = exchangeGraftHost;
		log.info("Currency exchange Graftcode host {}", exchangeGraftHost);
	}

	private InvocationContext facade() {
		if (facade == null) {
			synchronized (this) {
				if (facade == null) {
					log.info("Opening Graftcode WS to currency-exchange at {}", exchangeGraftHost);
					facade = RuntimeBridge.webSocket(
							new com.hypertube.utils.connectiondata.WsConnectionData(exchangeGraftHost))
							.jvm().getType(FACADE).execute();
				}
			}
		}
		return facade;
	}

	/** PID of the remote exchange process (not this JVM). */
	public long hostPid() {
		Object value = facade().invokeStaticMethod("hostPid").execute().getValue();
		return ((Number) value).longValue();
	}

	public CurrencyConversion retrieveExchangeValue(String from, String to) {
		InvocationContext one = facade().invokeStaticMethod("retrieveExchangeValue", from, to).execute();
		return toConversion(one);
	}

	private CurrencyConversion toConversion(InvocationContext exchange) {
		long id = ((Number) exchange.getInstanceField("id").execute().getValue()).longValue();
		String from = (String) exchange.getInstanceField("from").execute().getValue();
		String to = (String) exchange.getInstanceField("to").execute().getValue();
		Object multipleRaw = exchange.getInstanceField("conversionMultiple").execute().getValue();
		BigDecimal multiple = toBigDecimal(multipleRaw);
		String environment = (String) exchange.getInstanceField("environment").execute().getValue();
		CurrencyConversion conversion = new CurrencyConversion();
		conversion.setId(Long.valueOf(id));
		conversion.setFrom(from);
		conversion.setTo(to);
		conversion.setConversionMultiple(multiple);
		conversion.setEnvironment(environment);
		return conversion;
	}

	private static BigDecimal toBigDecimal(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof BigDecimal) {
			return (BigDecimal) value;
		}
		if (value instanceof Number) {
			return BigDecimal.valueOf(((Number) value).doubleValue());
		}
		return new BigDecimal(value.toString());
	}

}
