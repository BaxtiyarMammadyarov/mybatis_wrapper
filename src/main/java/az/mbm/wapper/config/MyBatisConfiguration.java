package az.mbm.wapper.config;

import az.mbm.wapper.mapper.GenericMyBatisMapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.datasource.pooled.PooledDataSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;

/**
 * MyBatis Configuration Utility
 * SqlSessionFactory qurulması üçün köməkçi sinfdir
 * Helper class to build SqlSessionFactory
 */
public class MyBatisConfiguration {

    /**
     * Config faylından SqlSessionFactory qurur
     * Builds SqlSessionFactory from config file
     */
    public static SqlSessionFactory buildSqlSessionFactory(String configFile) throws IOException {
        InputStream inputStream = MyBatisConfiguration.class
                .getClassLoader()
                .getResourceAsStream(configFile);
        return new SqlSessionFactoryBuilder().build(inputStream);
    }

    /**
     * DataSource ilə SqlSessionFactory qurur
     * Builds SqlSessionFactory with DataSource
     */
    public static SqlSessionFactory buildSqlSessionFactory(DataSource dataSource) {
        org.apache.ibatis.session.Configuration config = new org.apache.ibatis.session.Configuration();
        config.setEnvironment(new org.apache.ibatis.mapping.Environment(
                "development",
                new org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory(),
                dataSource
        ));

        // Register mapper
        config.addMapper(GenericMyBatisMapper.class);

        return new SqlSessionFactoryBuilder().build(config);
    }

    /**
     * Əsas test üçün SqlSessionFactory qurur
     * Builds SqlSessionFactory for testing with H2
     */
    public static SqlSessionFactory buildTestSqlSessionFactory() {
        PooledDataSource dataSource = new PooledDataSource();
        dataSource.setDriver("org.h2.Driver");
        dataSource.setUrl("jdbc:h2:mem:test");
        dataSource.setUsername("sa");
        dataSource.setPassword("");

        return buildSqlSessionFactory(dataSource);
    }
}
