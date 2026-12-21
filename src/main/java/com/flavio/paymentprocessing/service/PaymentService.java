package com.flavio.paymentprocessing.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flavio.paymentprocessing.dto.*;
import com.flavio.paymentprocessing.entity.OutboxEvent;
import com.flavio.paymentprocessing.entity.Payment;
import com.flavio.paymentprocessing.entity.PaymentAudit;
import com.flavio.paymentprocessing.entity.User;
import com.flavio.paymentprocessing.enums.OutboxStatus;
import com.flavio.paymentprocessing.enums.PaymentStatus;
import com.flavio.paymentprocessing.exception.BusinessException;
import com.flavio.paymentprocessing.repository.OutboxEventRepository;
import com.flavio.paymentprocessing.repository.PaymentAuditRepository;
import com.flavio.paymentprocessing.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentAuditRepository paymentAuditRepository;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;
    private final OutboxEventRepository outboxEventRepository;

    @Transactional
    public PaymentResponseDTO createPayment(
            CreatePaymentRequestDTO request,
            User user,
            String idempotencyKey
    ) {

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException("Idempotency-Key header is required");
        }

        String existingPaymentId =
                idempotencyService.getPaymentId(idempotencyKey);

        // 🔥 Já existe pagamento com essa chave
        if (existingPaymentId != null) {

            Payment existingPayment =
                    findPaymentById(UUID.fromString(existingPaymentId));

            validateOwnership(existingPayment, user);

            return mapToResponse(existingPayment);
        }

        // 🔥 Criar novo pagamento
        Payment payment = Payment.builder()
                .user(user)
                .amount(request.amount())
                .description(request.description())
                .status(PaymentStatus.PENDING)
                .build();

        Payment savedPayment = paymentRepository.save(payment);

        saveAudit(
                savedPayment,
                null,
                PaymentStatus.PENDING,
                "Payment created"
        );

        // 🔥 Salvar evento na outbox
        saveOutboxEvent(savedPayment);

        // 🔥 Salvar chave no Redis
        idempotencyService.savePaymentId(
                idempotencyKey,
                savedPayment.getId().toString()
        );

        return mapToResponse(savedPayment);
    }

    public PaymentResponseDTO getPaymentById(UUID paymentId, User user) {
        Payment payment = findPaymentById(paymentId);

        validateOwnership(payment, user);

        return mapToResponse(payment);
    }

    public List<PaymentResponseDTO> getPaymentsByUser(User user) {
        return paymentRepository.findByUser(user)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public List<PaymentHistoryResponseDTO> getPaymentHistory(UUID paymentId, User user) {
        Payment payment = findPaymentById(paymentId);

        validateOwnership(payment, user);

        return paymentAuditRepository.findByPayment(payment)
                .stream()
                .map(audit -> new PaymentHistoryResponseDTO(
                        audit.getOldStatus(),
                        audit.getNewStatus(),
                        audit.getReason(),
                        audit.getChangedAt()
                ))
                .toList();
    }

    @Transactional
    public PaymentResponseDTO refundPayment(UUID paymentId, RefundRequestDTO request, User user) {
        Payment payment = findPaymentById(paymentId);

        validateOwnership(payment, user);

        if (payment.getStatus() != PaymentStatus.APPROVED) {
            throw new BusinessException("Only approved payments can be refunded");
        }

        PaymentStatus oldStatus = payment.getStatus();

        payment.setStatus(PaymentStatus.REFUNDED);

        Payment updatedPayment = paymentRepository.save(payment);

        saveAudit(
                updatedPayment,
                oldStatus,
                PaymentStatus.REFUNDED,
                request.reason()
        );

        return mapToResponse(updatedPayment);
    }

    private Payment findPaymentById(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new BusinessException("Payment not found"));
    }

    private void validateOwnership(Payment payment, User user) {
        if (!payment.getUser().getId().equals(user.getId())) {
            throw new BusinessException("Access denied");
        }
    }

    private void saveAudit(
            Payment payment,
            PaymentStatus oldStatus,
            PaymentStatus newStatus,
            String reason
    ) {
        PaymentAudit audit = PaymentAudit.builder()
                .payment(payment)
                .oldStatus(oldStatus)
                .newStatus(newStatus)
                .reason(reason)
                .correlationId(payment.getCorrelationId())
                .build();

        paymentAuditRepository.save(audit);
    }

    private void saveOutboxEvent(Payment payment) {

        try {

            PaymentCreatedEvent event =
                    new PaymentCreatedEvent(
                            payment.getId(),
                            payment.getUser().getId(),
                            payment.getAmount(),
                            payment.getStatus().name(),
                            payment.getCorrelationId()
                    );

            String payload =
                    objectMapper.writeValueAsString(event);

            OutboxEvent outboxEvent =
                    OutboxEvent.builder()
                            .aggregateType("PAYMENT")
                            .aggregateId(payment.getId())
                            .eventType("PAYMENT_CREATED")
                            .payload(payload)
                            .status(OutboxStatus.PENDING)
                            .build();

            outboxEventRepository.save(outboxEvent);

        } catch (Exception ex) {
            throw new RuntimeException(
                    "Failed to save outbox event",
                    ex
            );
        }
    }

    private PaymentResponseDTO mapToResponse(Payment payment) {
        return new PaymentResponseDTO(
                payment.getId(),
                payment.getAmount(),
                payment.getDescription(),
                payment.getStatus(),
                payment.getCorrelationId(),
                payment.getCreatedAt()
        );
    }
}