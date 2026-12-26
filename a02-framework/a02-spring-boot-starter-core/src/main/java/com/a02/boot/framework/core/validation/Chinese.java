package com.a02.boot.framework.core.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/**
 * 只允许当前 JDK 识别的汉字。允许 null 和空串，必填时另加 {@code @NotBlank}。
 * <p>若按汉字个数限长，使用本模块默认的 Hibernate Validator 时可以这样写：</p>
 * <pre>{@code
 * @Chinese
 * @org.hibernate.validator.constraints.CodePointLength(max = 2)
 * String name;
 * }</pre>
 * “𠮷野”有两个码点，但 {@code String.length()} 为 3。
 * 在同一字段上使用 {@code @Size(max = 2)} 会把这个值拒掉。
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = ChineseValidator.class)
public @interface Chinese {

    String message() default "只能输入中文";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
