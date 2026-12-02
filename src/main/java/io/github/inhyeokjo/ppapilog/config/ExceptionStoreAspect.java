package io.github.inhyeokjo.ppapilog.config;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;

import io.github.inhyeokjo.ppapilog.domain.LogContext;

/**
 * {@code @ExceptionHandler} 메서드로 전달되는 예외를 저장해 DETAIL 로그의 stack_trace에 남긴다.
 * 특정 프로젝트의 ExceptionHandler 클래스에 의존하지 않도록 어노테이션 기반 pointcut을 사용한다.
 */
@Aspect
public class ExceptionStoreAspect {

	@Before("@annotation(org.springframework.web.bind.annotation.ExceptionHandler)")
	public void storeException(JoinPoint joinPoint) {
		Object[] args = joinPoint.getArgs();
		for (Object arg : args) {
			if (arg instanceof Throwable throwable) {
				LogContext.setException(throwable);
			}
		}
	}
}
