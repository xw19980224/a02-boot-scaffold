package com.a02.boot.demo.controller;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.core.validation.Mobile;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

/** 导入前仅校验格式，返回需要修改的下标，不回显手机号。 */
@RestController
@RequiredArgsConstructor
public class MobileBatchController {

    private final Validator validator;

    /**
     * 待检查的手机号，以提交顺序为准。
     *
     * @param mobiles 一次提交 1 到 100 项
     */
    public record Batch(List<@NotBlank @Mobile String> mobiles) {
    }

    /**
     * 批量格式校验的结果。
     *
     * @param invalidIndexes 从 0 开始的出错下标，去重并升序排列
     */
    public record CheckResult(List<Integer> invalidIndexes) {
    }

    /**
     * 检查手机号格式，不保存或回显号码。
     *
     * @param batch 待检查的批次
     * @return 批次数量不合法时无数据，其他情况返回出错下标，全部通过时列表为空
     */
    @PostMapping("/demo/mobiles/check")
    public ApiResponse<CheckResult> check(@RequestBody(required = false) Batch batch) {
        // 先检查条数，再逐项校验。此处限制的是校验量，不是 HTTP 请求体大小。
        if (batch == null || batch.mobiles() == null || batch.mobiles().isEmpty() || batch.mobiles().size() > 100) {
            return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), "请提交 1 到 100 个手机号");
        }

        // 一项可能同时违反两个约束。读结构化下标，不解析错误文案或路径字符串。
        SortedSet<Integer> indexes = new TreeSet<>();
        for (var violation : validator.validate(batch)) {
            for (var node : violation.getPropertyPath()) {
                if (node.getIndex() != null) {
                    indexes.add(node.getIndex());
                }
            }
        }
        CheckResult result = new CheckResult(List.copyOf(indexes));
        return indexes.isEmpty()
                ? ApiResponse.success(result)
                : ApiResponse.restResult(result, ResponseEnum.BAD_REQUEST.getCode(), "部分手机号格式不正确");
    }
}
