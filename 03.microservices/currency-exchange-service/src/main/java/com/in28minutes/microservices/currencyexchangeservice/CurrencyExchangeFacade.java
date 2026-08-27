package com.in28minutes.microservices.currencyexchangeservice;

import java.math.BigDecimal;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Public Graftcode contract for currency-exchange. Runs in the exchange process.
 * Wraps the same lookup as {@link CurrencyExchangeRepository#findByFromAndTo}
 * on the original JPA {@link CurrencyExchange} entity, seeded from {@code data.sql}.
 * {@link CurrencyExchangeController} and the JPA repository stay as-is.
 */
public class CurrencyExchangeFacade {

	private static final Object LOCK = new Object();
	private static volatile ConcurrentHashMap<String, CurrencyExchange> store;

	public static long hostPid() {
		return ProcessHandle.current().pid();
	}

	private static ConcurrentHashMap<String, CurrencyExchange> repo() {
		if (store != null) {
			return store;
		}
		synchronized (LOCK) {
			if (store == null) {
				ConcurrentHashMap<String, CurrencyExchange> map = new ConcurrentHashMap<String, CurrencyExchange>();
				put(map, new CurrencyExchange(10001L, "USD", "INR", new BigDecimal("65")));
				put(map, new CurrencyExchange(10002L, "EUR", "INR", new BigDecimal("75")));
				put(map, new CurrencyExchange(10003L, "AUD", "INR", new BigDecimal("25")));
				store = map;
				System.out.println("[exchange pid=" + hostPid()
						+ "] CurrencyExchange store ready (data.sql seed USD/EUR/AUD to INR)");
			}
		}
		return store;
	}

	private static void put(ConcurrentHashMap<String, CurrencyExchange> map, CurrencyExchange row) {
		map.put(key(row.getFrom(), row.getTo()), row);
	}

	private static String key(String from, String to) {
		return from + "->" + to;
	}

	/**
	 * Same lookup as {@link CurrencyExchangeRepository#findByFromAndTo} /
	 * {@link CurrencyExchangeController#retrieveExchangeValue}.
	 * Sets {@code environment} to {@code gg-<pid>} so callers can see the remote node.
	 */
	public static CurrencyExchangeDto retrieveExchangeValue(String from, String to) {
		System.out.println("[exchange pid=" + hostPid() + "] retrieveExchangeValue(" + from + ", " + to + ")");
		CurrencyExchange currencyExchange = repo().get(key(from, to));
		if (currencyExchange == null) {
			throw new RuntimeException("Unable to Find data for " + from + " to " + to);
		}
		currencyExchange.setEnvironment("gg-" + hostPid());
		return CurrencyExchangeDto.from(currencyExchange);
	}

}
