package az.mbm.wapper.spring;

import az.mbm.wapper.core.MyBatisQuerySession;
import az.mbm.wapper.core.SqlLogging;
import az.mbm.wapper.mapper.GenericMyBatisMapper;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Spring Boot auto-configuration.
 * İstifadəçi tərəfində SqlSession inject etmək və @MapperScan("az.mbm.wapper.mapper") yazmaq lazım deyil:
 * - GenericMyBatisMapper MyBatis konfiqurasiyasına qeydiyyatdan keçirilir
 * - Spring-in SqlSessionTemplate-i (thread-safe, @Transactional ilə işləyir) default session kimi qurulur
 * Bundan sonra MyBatisQuery...execute() parametrsiz işləyir.
 */
@AutoConfiguration(afterName = "org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration")
@ConditionalOnClass({SqlSessionFactory.class, SqlSessionTemplate.class})
public class MyBatisFluentAutoConfiguration {

    /** application.yaml: mybatis-fluent.show-sql=true -> generasiya olunan SQL INFO səviyyəsində loglanır */
    public static final String SHOW_SQL_PROPERTY = "mybatis-fluent.show-sql";

    @Bean
    @ConditionalOnMissingBean
    public MyBatisFluentInitializer myBatisFluentInitializer(ObjectProvider<SqlSessionTemplate> templates,
                                                             ObjectProvider<SqlSessionFactory> factories,
                                                             Environment environment) {
        SqlLogging.setShowSql(environment.getProperty(SHOW_SQL_PROPERTY, Boolean.class, false));
        return new MyBatisFluentInitializer(templates, factories);
    }

    public static class MyBatisFluentInitializer implements SmartInitializingSingleton {
        private static final Logger logger = LoggerFactory.getLogger(MyBatisFluentInitializer.class);

        private final ObjectProvider<SqlSessionTemplate> templates;
        private final ObjectProvider<SqlSessionFactory> factories;

        MyBatisFluentInitializer(ObjectProvider<SqlSessionTemplate> templates,
                                 ObjectProvider<SqlSessionFactory> factories) {
            this.templates = templates;
            this.factories = factories;
        }

        @Override
        public void afterSingletonsInstantiated() {
            SqlSessionTemplate template = templates.getIfUnique();
            if (template == null) {
                SqlSessionFactory factory = factories.getIfUnique();
                if (factory == null) {
                    logger.warn("MyBatis Fluent: tək SqlSessionFactory/SqlSessionTemplate tapılmadı, "
                            + "default session qurulmadı. execute(sqlSession) istifadə edin.");
                    return;
                }
                template = new SqlSessionTemplate(factory);
            }

            Configuration configuration = template.getConfiguration();
            if (!configuration.hasMapper(GenericMyBatisMapper.class)) {
                configuration.addMapper(GenericMyBatisMapper.class);
            }

            MyBatisQuerySession.setDefault(template);
            logger.info("MyBatis Fluent: default SqlSession quruldu (show-sql={})", SqlLogging.isShowSql());
        }
    }
}
