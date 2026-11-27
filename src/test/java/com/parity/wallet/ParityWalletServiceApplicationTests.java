package com.parity.wallet;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.parity.wallet.repository.AccountRepository;
import com.parity.wallet.repository.WalletTransactionRepository;

@SpringBootTest(properties = """
        spring.autoconfigure.exclude=\
        org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,\
        org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,\
        org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration
        """)
class ParityWalletServiceApplicationTests {

	@MockitoBean
	private AccountRepository accountRepository;

	@MockitoBean
	private WalletTransactionRepository walletTransactionRepository;

	@Test
	void contextLoads() {
	}

}
