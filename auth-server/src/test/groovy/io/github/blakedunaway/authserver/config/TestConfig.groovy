package io.github.blakedunaway.authserver.config

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import jakarta.persistence.EntityManagerFactory
import jakarta.validation.Validator
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.PropertySource
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Primary
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType
import org.springframework.orm.jpa.JpaTransactionManager
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.annotation.EnableTransactionManagement
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean

import javax.sql.DataSource

@TestConfiguration
@EnableJpaRepositories(basePackages = [
        "io.github.blakedunaway.authserver.integration.repository.jpa",
        "io.github.blakedunaway.billing.integration.repository.jpa"
])
@ComponentScan([
        "io.github.blakedunaway.authserver.integration.repository",
        "io.github.blakedunaway.authserver.mapper",
        "io.github.blakedunaway.billing.mapper",
        "io.github.blakedunaway.billing.integration.repository.implementation",
        "io.github.blakedunaway.authserver.security.token"
])
@EntityScan(basePackages = [
        "io.github.blakedunaway.authserver.integration.entity",
        "io.github.blakedunaway.billing.integration.entity"
])
@PropertySource("classpath:application.properties")
@EnableTransactionManagement
class TestConfig {

    @Primary
    @Bean
    DataSource dataSource() {
        return new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.HSQL)
                                            .build();
    }

    @Bean
    static PropertySourcesPlaceholderConfigurer propertySourcesPlaceholderConfigurer() {
        return new PropertySourcesPlaceholderConfigurer()
    }

    @Primary
    @Bean
    PasswordEncoder passwordEncoder() {
        return new Argon2PasswordEncoder(
                16,
                32,
                1,
                1 << 16,
                2
        );
    }

    @Primary
    @Bean
    LocalContainerEntityManagerFactoryBean entityManagerFactory(final DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setPackagesToScan("io.github.blakedunaway.authserver.integration.entity",
                                     "io.github.blakedunaway.billing.integration.entity");

        HibernateJpaVendorAdapter vendor = new HibernateJpaVendorAdapter();
        vendor.setGenerateDdl(true);
        factoryBean.setJpaVendorAdapter(vendor);

        Properties jpaProps = new Properties();

        jpaProps.put("hibernate.hbm2ddl.auto", "create-drop");
        jpaProps.put("hibernate.default_schema", "auth");
        jpaProps.put("hibernate.hbm2ddl.create_namespaces", "true");
        factoryBean.setJpaProperties(jpaProps);
        return factoryBean;
    }

    @Primary
    @Bean
    JpaTransactionManager transactionManager(final EntityManagerFactory entityManagerFactory) {
        JpaTransactionManager txManager = new JpaTransactionManager();
        txManager.setEntityManagerFactory(entityManagerFactory);
        return txManager;
    }

    @Bean
    Validator validator() {
        new LocalValidatorFactoryBean()
    }

    @Bean
    ObjectMapper objectMapper() {
        ObjectMapper om = new ObjectMapper();
        om.registerModule(new JavaTimeModule());
        return om;
    }
}
