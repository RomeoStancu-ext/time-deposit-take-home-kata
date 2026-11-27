package org.ikigaidigital.config;

import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.application.GetAllTimeDeposits;
import org.ikigaidigital.application.UpdateAllBalances;
import org.ikigaidigital.application.port.TimeDepositRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the framework-free domain and application classes into Spring. */
@Configuration
public class ApplicationConfig {

    @Bean
    TimeDepositCalculator timeDepositCalculator() {
        return new TimeDepositCalculator();
    }

    @Bean
    GetAllTimeDeposits getAllTimeDeposits(TimeDepositRepository repository) {
        return new GetAllTimeDeposits(repository);
    }

    @Bean
    UpdateAllBalances updateAllBalances(TimeDepositRepository repository, TimeDepositCalculator calculator) {
        return new UpdateAllBalances(repository, calculator);
    }
}
