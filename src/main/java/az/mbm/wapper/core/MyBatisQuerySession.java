package az.mbm.wapper.core;

import org.apache.ibatis.session.SqlSession;

/**
 * MyBatisQuery.execute() üçün default SqlSession saxlayıcısı.
 * Spring Boot-da MyBatisFluentAutoConfiguration bunu avtomatik doldurur (thread-safe SqlSessionTemplate ilə).
 * Spring olmayan mühitdə əl ilə: MyBatisQuerySession.setDefault(sqlSession).
 */
public final class MyBatisQuerySession {

    private static volatile SqlSession defaultSession;

    private MyBatisQuerySession() {
    }

    public static void setDefault(SqlSession session) {
        defaultSession = session;
    }

    public static SqlSession get() {
        SqlSession session = defaultSession;
        if (session == null) {
            throw new IllegalStateException(
                    "Default SqlSession tapılmadı. Spring Boot-da mybatis-spring-boot-starter əlavə edin "
                    + "(auto-configuration onu avtomatik qurur), və ya MyBatisQuerySession.setDefault(sqlSession) çağırın, "
                    + "və ya execute(sqlSession) istifadə edin.");
        }
        return session;
    }

    public static boolean isConfigured() {
        return defaultSession != null;
    }
}
