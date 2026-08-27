package com.in28minutes.microservices.currencyexchangeservice;

import java.math.BigDecimal;
import java.util.List;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;

/**
 * Public Graftcode contract for currency-exchange. Uses the original JPA
 * {@link CurrencyExchange} entity persisted with Hibernate/H2 (same store as
 * {@link CurrencyExchangeRepository} / {@code data.sql}).
 * {@link CurrencyExchangeController} and the repository stay as-is.
 */
public class CurrencyExchangeFacade {

	private static final Object LOCK = new Object();
	private static volatile SessionFactory sessionFactory;

	public static long hostPid() {
		return ProcessHandle.current().pid();
	}

	private static SessionFactory sf() {
		if (sessionFactory != null) {
			return sessionFactory;
		}
		synchronized (LOCK) {
			if (sessionFactory == null) {
				System.out.println("[exchange pid=" + hostPid() + "] building Hibernate SessionFactory");
				StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
						.applySetting("hibernate.connection.driver_class", "org.h2.Driver")
						.applySetting("hibernate.connection.url", "jdbc:h2:mem:exchangedb;DB_CLOSE_DELAY=-1")
						.applySetting("hibernate.connection.username", "sa")
						.applySetting("hibernate.connection.password", "")
						.applySetting("hibernate.hbm2ddl.auto", "create")
						.applySetting("hibernate.current_session_context_class", "thread")
						.build();
				sessionFactory = new MetadataSources(registry).addAnnotatedClass(CurrencyExchange.class)
						.buildMetadata().buildSessionFactory();
				Session session = sessionFactory.openSession();
				session.beginTransaction();
				session.persist(new CurrencyExchange(10001L, "USD", "INR", new BigDecimal("65")));
				session.persist(new CurrencyExchange(10002L, "EUR", "INR", new BigDecimal("75")));
				session.persist(new CurrencyExchange(10003L, "AUD", "INR", new BigDecimal("25")));
				session.getTransaction().commit();
				session.close();
				System.out.println("[exchange pid=" + hostPid() + "] JPA CurrencyExchange store ready (data.sql seed)");
			}
		}
		return sessionFactory;
	}

	public static CurrencyExchangeDto retrieveExchangeValue(String from, String to) {
		System.out.println("[exchange pid=" + hostPid() + "] retrieveExchangeValue(" + from + ", " + to + ")");
		Session session = sf().openSession();
		try {
			// HQL (not native): plain Hibernate creates table CurrencyExchange, not currency_exchange
			List<CurrencyExchange> found = session.createQuery(
					"select e from CurrencyExchange e where e.from = :from and e.to = :to",
					CurrencyExchange.class)
					.setParameter("from", from)
					.setParameter("to", to)
					.getResultList();
			if (found.isEmpty()) {
				throw new RuntimeException("Unable to Find data for " + from + " to " + to);
			}
			CurrencyExchange currencyExchange = found.get(0);
			currencyExchange.setEnvironment("gg-" + hostPid());
			CurrencyExchangeDto dto = CurrencyExchangeDto.from(currencyExchange);
			System.out.println("[exchange pid=" + hostPid() + "] returning id=" + dto.id
					+ " multiple=" + dto.conversionMultiple);
			return dto;
		} finally {
			session.close();
		}
	}

}
