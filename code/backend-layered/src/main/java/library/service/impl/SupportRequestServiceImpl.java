package library.service.impl;

import library.dto.request.SupportRequestDto;
import library.entity.SupportRequestEntity;
import library.repository.SupportRequestRepository;
import library.service.SupportRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SupportRequestServiceImpl implements SupportRequestService {

    private final SupportRequestRepository supportRequestRepository;

    @Override
    @Transactional
    public void createSupportRequest(SupportRequestDto request) {
        supportRequestRepository.save(SupportRequestEntity.builder()
                .name(request.getName())
                .email(request.getEmail())
                .subject(request.getSubject())
                .message(request.getMessage())
                .build());
    }
}
