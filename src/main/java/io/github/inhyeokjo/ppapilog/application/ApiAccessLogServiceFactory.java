package io.github.inhyeokjo.ppapilog.application;

import java.util.List;

import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ApiAccessLogServiceFactory {
	private final List<ApiAccessLogService> apiAccessLogServices;

	public ApiAccessLogService of(ApiAccessLogLevel apiAccessLogLevel) {
		return apiAccessLogServices.stream()
			.filter(apiAccessLogService -> apiAccessLogService.isAdapted(apiAccessLogLevel))
			.findAny()
			.orElseThrow(() -> new IllegalStateException(apiAccessLogLevel.name() + " : has no matching Service"));
	}

}
