package com.server.eureka.config;

import com.netflix.eureka.EurekaServerContext;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

import jakarta.annotation.PostConstruct;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class SelfPreservationConfig {
    
    private final EurekaServerContext eurekaServerContext;
    private final MeterRegistry meterRegistry;
    private Boolean lastLeaseExpirationEnabled;
    
    @PostConstruct
    public void initSelfPreservationMetrics() {
        try {
            // ✅ MeterRegistry에 직접 등록하는 방식으로 수정
            meterRegistry.gauge("eureka.server.renewal.threshold", this, 
                SelfPreservationConfig::getRenewalThreshold);
                
            meterRegistry.gauge("eureka.server.renewal.rate", this, 
                SelfPreservationConfig::getCurrentRenewalRate);
                
            meterRegistry.gauge("eureka.server.self.preservation.ratio", this, 
                SelfPreservationConfig::getSelfPreservationRatio);
                
            meterRegistry.gauge("eureka.server.lease.expiration.enabled", this,
                status -> status.eurekaServerContext.getRegistry().isLeaseExpirationEnabled() ? 1 : 0);
            log.info("Self-preservation metrics initialized");
            
        } catch (Exception e) {
            log.error("❌ Failed to initialize self-preservation metrics", e);
        }
    }
    
    @Scheduled(fixedDelay = 60_000)
    public void logSelfPreservationStatus() {
        try {
            var registry = eurekaServerContext.getRegistry();
            boolean expirationEnabled = registry.isLeaseExpirationEnabled();
            if (Boolean.valueOf(expirationEnabled).equals(lastLeaseExpirationEnabled)) {
                return;
            }
            if (!expirationEnabled) {
                log.warn("Eureka lease expiration paused: renewals={}, threshold={}",
                        registry.getNumOfRenewsInLastMin(), registry.getNumOfRenewsPerMinThreshold());
            } else if (lastLeaseExpirationEnabled != null) {
                log.info("Eureka lease expiration resumed: renewals={}, threshold={}",
                        registry.getNumOfRenewsInLastMin(), registry.getNumOfRenewsPerMinThreshold());
            }
            lastLeaseExpirationEnabled = expirationEnabled;
        } catch (RuntimeException failure) {
            log.error("Could not read Eureka lease expiration status", failure);
        }
    }

    public double getRenewalThreshold() {
        try {
            return (double) eurekaServerContext.getRegistry().getNumOfRenewsPerMinThreshold();
        } catch (Exception e) {
            log.warn("Cannot get renewal threshold", e);
            return 0.0;
        }
    }
    
    public double getCurrentRenewalRate() {
        try {
            long currentLong = eurekaServerContext.getRegistry().getNumOfRenewsInLastMin();
            double rate = (double) currentLong;
            
            // ✅ 디버그 로그도 올바른 포맷으로
            log.debug("Current renewal rate: {}", String.format("%.1f", rate));
            
            return rate;
        } catch (Exception e) {
            log.warn("Cannot get current renewal rate: {}", e.getMessage());
            return 0.0;
        }
    }
    
    public double getSelfPreservationRatio() {
        try {
            int threshold = eurekaServerContext.getRegistry().getNumOfRenewsPerMinThreshold();
            long currentLong = eurekaServerContext.getRegistry().getNumOfRenewsInLastMin();
            int current = (int) Math.min(currentLong, Integer.MAX_VALUE);
            
            double ratio = threshold > 0 ? (double) current / threshold : 0.0;
            
            // ✅ 올바른 포맷팅
            log.trace("Self-preservation ratio calculated: {} (current: {}, threshold: {})", 
                String.format("%.4f", ratio), current, threshold);
        
            return ratio;
        } catch (Exception e) {
            log.warn("Cannot calculate self-preservation ratio: {}", e.getMessage());
            return 0.0;
        }
    }
    
    /**
     * ✅ Self-preservation 상태 정보 반환 (API용)
     */
    public SelfPreservationStatus getSelfPreservationStatus() {
        try {
            boolean enabled = eurekaServerContext.getRegistry().isSelfPreservationModeEnabled();
            int threshold = eurekaServerContext.getRegistry().getNumOfRenewsPerMinThreshold();
            long currentLong = eurekaServerContext.getRegistry().getNumOfRenewsInLastMin();
            int current = (int) Math.min(currentLong, Integer.MAX_VALUE);
            double ratio = threshold > 0 ? (double) current / threshold : 0.0;
            
            return SelfPreservationStatus.builder()
                .enabled(enabled)
                .threshold(threshold)
                .current(current)
                .ratio(ratio)
                .status(getPreservationStatusText(eurekaServerContext.getRegistry().isLeaseExpirationEnabled()))
                .build();
                
        } catch (Exception e) {
            log.error("Error getting self-preservation status", e);
            return SelfPreservationStatus.builder()
                .enabled(false)
                .threshold(0)
                .current(0)
                .ratio(0.0)
                .status("ERROR: " + e.getMessage())
                .build();
        }
    }
    
    private String getPreservationStatusText(boolean expirationEnabled) {
        return expirationEnabled ? "HEALTHY - Normal instance management" : "ACTIVE - Lease expiration paused";
    }

    /**
     * ✅ Self-preservation 상태 정보 클래스
     */
    @lombok.Data
    @lombok.Builder
    public static class SelfPreservationStatus {
        private boolean enabled;
        private int threshold;
        private int current;
        private double ratio;
        private String status;
    }
}