import java.math.BigDecimal;

import com.in28minutes.microservices.currencyconversionservice.CurrencyConversion;
import com.in28minutes.microservices.currencyconversionservice.CurrencyExchangeProxy;

/**
 * Separate-JVM caller. Uses conversion-service CurrencyExchangeProxy to talk to
 * the currency-exchange Graftcode node over WS. Must not load the exchange
 * Spring app / repository in this process.
 */
public class SmokeRemote {

	public static void main(String[] args) {
		int code = 1;
		try {
			long callerPid = ProcessHandle.current().pid();
			String host = env("CURRENCY_EXCHANGE_GRAFT_HOST", "ws://localhost:19480/ws");
			System.out.println("== Graftcode min smoke (remote exchange node) ==");
			System.out.println("caller pid          = " + callerPid);
			System.out.println("exchange host       = " + host);

			CurrencyExchangeProxy proxy = new CurrencyExchangeProxy(host);

			long exchangePid = proxy.hostPid();
			System.out.println("exchange.hostPid()  = " + exchangePid);

			if (exchangePid == callerPid) {
				fail("exchange.hostPid() equals caller pid — call stayed in-process");
			}

			CurrencyConversion dto = proxy.retrieveExchangeValue("USD", "INR");
			BigDecimal multiple = dto.getConversionMultiple();
			System.out.println("retrieveExchangeValue(USD,INR) id=" + dto.getId() + " multiple=" + multiple
					+ " environment=" + dto.getEnvironment());

			if (multiple == null || multiple.compareTo(new BigDecimal("65")) != 0) {
				fail("expected USD→INR multiple 65, got " + multiple);
			}

			System.out.println("REMOTE PROOF: caller pid=" + callerPid + " exchange pid=" + exchangePid
					+ " — CurrencyExchangeProxy crossed WS to other process.");
			System.out.println("SMOKE TEST PASSED");
			code = 0;
		} catch (Throwable t) {
			System.out.println("SMOKE TEST FAILED: " + t);
			t.printStackTrace(System.out);
			code = 1;
		} finally {
			System.out.flush();
			System.err.flush();
			System.exit(code);
		}
	}

	private static String env(String key, String fallback) {
		String value = System.getenv(key);
		if (value == null || value.trim().isEmpty()) {
			return fallback;
		}
		return value.trim();
	}

	private static void fail(String message) {
		System.out.println("SMOKE TEST FAILED: " + message);
		throw new IllegalStateException(message);
	}

}
