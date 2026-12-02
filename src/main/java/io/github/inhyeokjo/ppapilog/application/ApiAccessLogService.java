package io.github.inhyeokjo.ppapilog.application;

import java.time.LocalDateTime;

import io.github.inhyeokjo.ppapilog.domain.ApiAccessLog;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public interface ApiAccessLogService {

	boolean isAdapted(ApiAccessLogLevel apiAccessLogLevel);

	ApiAccessLog saveApiAccessLog(HttpServletRequest request, HttpServletResponse response, LocalDateTime requestTime, boolean isRest);
}
