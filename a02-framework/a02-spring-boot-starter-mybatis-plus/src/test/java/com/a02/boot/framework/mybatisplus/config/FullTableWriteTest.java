package com.a02.boot.framework.mybatisplus.config;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FullTableWriteTest {

    @Test
    void blocksUpdateWhenDynamicFilterIsAbsent() throws SQLException {
        withProducts("true", mapper -> {
            var error = assertThrows(PersistenceException.class, () -> mapper.reprice(null));
            assertInstanceOf(MybatisPlusException.class, error.getCause());
            assertEquals(List.of(10, 20), mapper.prices());
        });
    }

    @Test
    void blocksUnconditionalDelete() throws SQLException {
        withProducts("true", mapper -> {
            var error = assertThrows(PersistenceException.class, () -> mapper.removeAll());
            assertInstanceOf(MybatisPlusException.class, error.getCause());
            assertEquals(List.of(10, 20), mapper.prices());
        });
    }

    @Test
    void allowsTargetedWrites() throws SQLException {
        withProducts("true", mapper -> {
            assertEquals(1, mapper.reprice(2));
            assertEquals(List.of(10, 30), mapper.prices());
            assertEquals(1, mapper.remove(1));
            assertEquals(List.of(30), mapper.prices());
        });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "false")
    void keepsExistingBehaviorUnlessEnabled(String setting) throws SQLException {
        withProducts(setting, mapper -> {
            assertEquals(2, mapper.reprice(null));
            assertEquals(2, mapper.removeAll());
        });
    }

    private void withProducts(String setting, Consumer<ProductMapper> test) throws SQLException {
        try (var context = new AnnotationConfigApplicationContext()) {
            var sources = context.getEnvironment().getPropertySources();
            sources.remove("systemProperties");
            sources.remove("systemEnvironment");
            if (setting != null) {
                sources.addFirst(new MapPropertySource(
                        "test", Map.of("a02.mybatis-plus.block-attack.enabled", setting)));
            }
            context.register(MybatisPlusAutoConfiguration.class);
            context.refresh();

            var source = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:", "sa", "");
            var config = new MybatisConfiguration(new Environment("test", new JdbcTransactionFactory(), source));
            config.addInterceptor(context.getBean(MybatisPlusInterceptor.class));
            config.addMapper(ProductMapper.class);
            try (var session = new MybatisSqlSessionFactoryBuilder().build(config).openSession(true);
                 var statement = session.getConnection().createStatement()) {
                statement.execute("CREATE TABLE product (id INT PRIMARY KEY, price INT)");
                statement.execute("INSERT INTO product VALUES (1, 10), (2, 20)");
                test.accept(session.getMapper(ProductMapper.class));
            }
        }
    }

    interface ProductMapper {
        @Update("<script>UPDATE product SET price = 30 <where><if test='id != null'>id = #{id}</if></where></script>")
        int reprice(@Param("id") Integer id);

        @Delete("DELETE FROM product")
        int removeAll();

        @Delete("DELETE FROM product WHERE id = #{id}")
        int remove(@Param("id") int id);

        @Select("SELECT price FROM product ORDER BY id")
        List<Integer> prices();
    }
}
