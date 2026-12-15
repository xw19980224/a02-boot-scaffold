package com.a02.boot.framework.mybatisplus;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpLogic;
import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.common.entity.BaseEntity;
import com.a02.boot.framework.mybatisplus.config.MybatisPlusAutoConfiguration;
import com.a02.boot.framework.mybatisplus.handler.InjectionMetaObjectHandler;
import com.a02.boot.framework.sa.helper.LoginHelper;
import com.a02.boot.framework.sa.provider.StpLogicProvider;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 验证 {@link MybatisPlusAutoConfiguration} 与 {@link InjectionMetaObjectHandler}
 * 按容器中的 {@link StpLogicProvider} 正确解析多账号体系（如 ADMIN / USER）操作人。
 */
class MultiAccountAuditAutoFillTest {

    private static final class SampleEntity extends BaseEntity {
    }

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MybatisPlusAutoConfiguration.class));

    @Test
    void insertAndUpdateFillShouldUseConfiguredStpLogicProviderInsteadOfHardcodedDefault() {
        StpLogic adminLogic = mock(StpLogic.class);
        SaSession adminSession = new SaSession("admin-audit-session");
        when(adminLogic.isLogin()).thenReturn(true);
        when(adminLogic.getSession()).thenReturn(adminSession);

        LoginUser admin = new LoginUser();
        admin.setUserId(9527L);
        admin.setUsername("admin_alice");
        LoginHelper.login(adminLogic, admin);

        InjectionMetaObjectHandler handler = new InjectionMetaObjectHandler(() -> adminLogic);
        SampleEntity entity = new SampleEntity();
        MetaObject metaObject = SystemMetaObject.forObject(entity);

        // StpKit.DEFAULT 未登录且未启动 Web 上下文，但应通过 adminLogic 正确填充为 9527
        handler.insertFill(metaObject);
        assertEquals("9527", entity.getCreateBy());
        assertEquals("9527", entity.getUpdateBy());
        assertNotNull(entity.getCreateTime());
        assertEquals(entity.getCreateTime(), entity.getUpdateTime());

        // 切换当前管理员用户（仅含 username）后执行更新填充
        LoginUser reviewer = new LoginUser();
        reviewer.setUserId(null);
        reviewer.setUsername("reviewer_bob");
        adminSession.set(LoginHelper.LOGIN_USER_KEY, reviewer);

        handler.updateFill(metaObject);
        assertEquals("9527", entity.getCreateBy());
        assertEquals("reviewer_bob", entity.getUpdateBy());
    }

    @Test
    void shouldFallbackToSystemWhenNotLoggedInOrBlankUsernameOrProviderFails() {
        StpLogic portalLogic = mock(StpLogic.class);
        SaSession portalSession = new SaSession("portal-blank-session");
        when(portalLogic.isLogin()).thenReturn(true);
        when(portalLogic.getSession()).thenReturn(portalSession);

        LoginUser blankUser = new LoginUser();
        blankUser.setUserId(null);
        blankUser.setUsername("   ");
        portalSession.set(LoginHelper.LOGIN_USER_KEY, blankUser);

        InjectionMetaObjectHandler handler = new InjectionMetaObjectHandler(() -> portalLogic);
        SampleEntity e1 = new SampleEntity();
        handler.insertFill(SystemMetaObject.forObject(e1));
        assertEquals("system", e1.getCreateBy());
        assertEquals("system", e1.getUpdateBy());

        // 注销/未登录状态下回退为 system，不误读其他体系会话
        when(portalLogic.isLogin()).thenReturn(false);
        SampleEntity e2 = new SampleEntity();
        handler.insertFill(SystemMetaObject.forObject(e2));
        assertEquals("system", e2.getCreateBy());
        assertEquals("system", e2.getUpdateBy());

        // StpLogicProvider 读取异常时降级为 system，不影响持久化写入
        InjectionMetaObjectHandler failingHandler = new InjectionMetaObjectHandler(() -> {
            throw new IllegalStateException("no web context");
        });
        SampleEntity e3 = new SampleEntity();
        failingHandler.insertFill(SystemMetaObject.forObject(e3));
        assertEquals("system", e3.getCreateBy());
        assertEquals("system", e3.getUpdateBy());
    }

    @Test
    void noArgConstructorShouldRemainBackwardCompatible() {
        InjectionMetaObjectHandler handler = new InjectionMetaObjectHandler();
        SampleEntity entity = new SampleEntity();
        handler.insertFill(SystemMetaObject.forObject(entity));
        assertEquals("system", entity.getCreateBy());
        assertEquals("system", entity.getUpdateBy());
    }

    @Test
    void autoConfigurationShouldWireCustomStpLogicProviderBean() {
        StpLogic customLogic = mock(StpLogic.class);
        SaSession session = new SaSession("custom-bean-session");
        when(customLogic.isLogin()).thenReturn(true);
        when(customLogic.getSession()).thenReturn(session);

        LoginUser user = new LoginUser();
        user.setUserId(42L);
        user.setUsername("portal_42");
        LoginHelper.login(customLogic, user);

        contextRunner
                .withBean(StpLogicProvider.class, () -> () -> customLogic)
                .run(context -> {
                    assertTrue(context.containsBean("metaObjectHandler"));
                    MetaObjectHandler handler = context.getBean(MetaObjectHandler.class);
                    SampleEntity entity = new SampleEntity();
                    handler.insertFill(SystemMetaObject.forObject(entity));
                    assertEquals("42", entity.getCreateBy());
                    assertEquals("42", entity.getUpdateBy());
                });
    }

    @Test
    void autoConfigurationShouldStartCleanlyWithoutStpLogicProviderBean() {
        contextRunner.run(context -> {
            assertTrue(context.containsBean("metaObjectHandler"));
            MetaObjectHandler handler = context.getBean(MetaObjectHandler.class);
            SampleEntity entity = new SampleEntity();
            handler.insertFill(SystemMetaObject.forObject(entity));
            assertEquals("system", entity.getCreateBy());
        });
    }
}
