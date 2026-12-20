package library.service.impl;

import jakarta.servlet.http.HttpServletRequest;
import library.config.ClientIpResolver;
import library.entity.SystemLogEntity;
import library.entity.UserEntity;
import library.repository.SystemLogRepository;
import library.repository.UserRepository;
import library.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
@RequiredArgsConstructor
@Slf4j
public class SystemLogServiceImpl implements SystemLogService {

    private final SystemLogRepository systemLogRepository;
    private final UserRepository userRepository;
    private final ClientIpResolver clientIpResolver;

    @Override
    @Transactional
    public void logAction(String action, String details) {
        UserEntity user = null;
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.isAuthenticated() && !authentication.getPrincipal().equals("anonymousUser")) {
                String email = (String) authentication.getPrincipal();
                user = userRepository.findByEmail(email).orElse(null);
            }
        } catch (Exception e) {
            log.warn("Could not get user from security context", e);
        }
        logAction(user, action, details, library.common.constant.SystemLogConstants.STATUS_SUCCESS);
    }

    @Override
    @Transactional
    public void logAction(String action, String details, String status) {
        UserEntity user = null;
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.isAuthenticated() && !authentication.getPrincipal().equals("anonymousUser")) {
                String email = (String) authentication.getPrincipal();
                user = userRepository.findByEmail(email).orElse(null);
            }
        } catch (Exception e) {
            log.warn("Could not get user from security context", e);
        }
        logAction(user, action, details, status);
    }

    @Override
    @Transactional
    public void logAction(UserEntity user, String action, String details) {
        logAction(user, action, details, library.common.constant.SystemLogConstants.STATUS_SUCCESS);
    }

    @Override
    @Transactional
    public void logAction(UserEntity user, String action, String details, String status) {
        try {
            String ipAddress = null;
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                ipAddress = clientIpResolver.resolve(request);
            }

            SystemLogEntity logEntity = SystemLogEntity.builder()
                    .user(user)
                    .action(action)
                    .details(details)
                    .status(status)
                    .ipAddress(ipAddress)
                    .build();

            systemLogRepository.save(logEntity);
        } catch (Exception e) {
            log.error("Failed to save system log", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<library.dto.SystemLogDTO> getSystemLogs(org.springframework.data.domain.Pageable pageable) {
        return systemLogRepository.findAllByOrderByCreatedAtDesc(pageable).map(entry -> library.dto.SystemLogDTO.builder()
                .id(entry.getId())
                .userId(entry.getUser() != null ? entry.getUser().getId() : null)
                .userEmail(entry.getUser() != null ? entry.getUser().getEmail() : null)
                .userFullName(entry.getUser() != null ? entry.getUser().getFullName() : null)
                .action(entry.getAction())
                .details(entry.getDetails())
                .ipAddress(entry.getIpAddress())
                .status(entry.getStatus() != null ? entry.getStatus() : library.common.constant.SystemLogConstants.STATUS_SUCCESS)
                .createdAt(entry.getCreatedAt())
                .build());
    }
}
