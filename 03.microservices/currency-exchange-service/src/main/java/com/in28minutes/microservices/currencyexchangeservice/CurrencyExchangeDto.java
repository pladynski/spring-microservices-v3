package com.in28minutes.microservices.currencyexchangeservice;

import java.math.BigDecimal;

/**
 * Portable Graftcode DTO for currency exchange (primitives + String).
 * Entity {@link CurrencyExchange} stays JPA-only and is not on the graft surface.
 */
public class CurrencyExchangeDto {

	public long id;
	public String from;
	public String to;
	public String conversionMultiple;
	public String environment;

	public CurrencyExchangeDto() {
	}

	public CurrencyExchangeDto(long id, String from, String to, String conversionMultiple,
			String environment) {
		this.id = id;
		this.from = from;
		this.to = to;
		this.conversionMultiple = conversionMultiple;
		this.environment = environment;
	}

	public static CurrencyExchangeDto from(CurrencyExchange entity) {
		BigDecimal multiple = entity.getConversionMultiple();
		return new CurrencyExchangeDto(entity.getId().longValue(), entity.getFrom(), entity.getTo(),
				multiple == null ? null : multiple.toPlainString(), entity.getEnvironment());
	}

}
