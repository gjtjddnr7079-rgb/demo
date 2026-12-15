package com.example.demo.model.service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.demo.model.domain.Enrollment;
import com.example.demo.model.domain.Member;
import com.example.demo.model.domain.Post;
import com.example.demo.model.repository.EnrollmentRepository;
import com.example.demo.model.repository.MemberRepository;
import com.example.demo.model.repository.PostRepository;
import org.springframework.context.ApplicationEventPublisher;
import com.example.demo.model.dto.Notification;
import com.example.demo.model.dto.SeatMessage;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.Set;
import java.util.TreeSet;


@Service // [11주차] 단계 4 : 신청 서비스
public class EnrollmentService {

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired // [12주차] 실시간 메시지 이벤트 발행
    private ApplicationEventPublisher eventPublisher;

    // 내 신청 내역 조회
    public List<Enrollment> findMine(String username) {
        return enrollmentRepository.findByMember_UsernameOrderByIdDesc(username);
    }

    @Transactional
    public int confirm(String username, Collection<Long> postIds) {
        if (postIds.isEmpty()) {
            throw new IllegalStateException("바구니가 비어 있습니다.");
        }

        Member member = memberRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalStateException("회원이 존재하지 않습니다."));

Set<Long> sortedIds = new TreeSet<>(postIds);
        for (Long postId : sortedIds) {
            // [13주차] 단계 3 : findById -> findByIdForUpdate (잠그고 읽는다)
            Post post = postRepository.findByIdForUpdate(postId)
                    .orElseThrow(() -> new IllegalStateException("삭제된 모집글이 바구니에 있습니다."));

            // [13주차] 단계 1 : API는 화면(담기 버튼)을 거치지 않으므로 서버에서 모집글 여부 재검사
            if (!post.isRecruit()) {
                throw new IllegalStateException("모집글이 아닙니다 : " + post.getTitle());
            }

            if (enrollmentRepository.existsByMemberAndPost(member, post)) {
                throw new IllegalStateException("이미 신청한 모집글입니다 : " + post.getTitle());
            }

            if (post.isFull()) {
                throw new IllegalStateException("정원이 마감되었습니다 : " + post.getTitle());
            }

            Enrollment enrollment = new Enrollment();
            enrollment.setMember(member);
            enrollment.setPost(post);
            enrollment.setCreatedAt(LocalDateTime.now());

            // [13주차] 단계 4 : UNIQUE 위반(동시 중복 신청) 시 500 대신 409 안내 예외로 변환
            try {
                enrollmentRepository.save(enrollment); // ① INSERT 신청 내역
            } catch (DataIntegrityViolationException e) {
                throw new IllegalStateException("이미 신청한 모집글입니다 : " + post.getTitle());
            }

            // ② UPDATE 신청 인원 +1
            post.setAppliedCount(post.getAppliedCount() + 1);
            postRepository.save(post);

            // [12주차] 실시간 남은 자리 및 개인 알림 이벤트 발행
            eventPublisher.publishEvent(SeatMessage.from(post));

            String writer = post.getAuthor().getUsername();
            if (!writer.equals(username)) {
                eventPublisher.publishEvent(new Notification(
                        writer,
                        member.getName() + "님이 '" + post.getTitle() + "' 에 신청했습니다. ("
                                + post.getAppliedCount() + "/" + post.getCapacity() + ")",
                        post.getId()
                ));
            }
        }

        return sortedIds.size();
    }

    // 연습 ① : 신청 취소 (본인 확인 + 변경 감지로 인원 -1 + 내역 삭제)
    @Transactional
    public void cancel(Long enrollmentId, String username) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new IllegalStateException("존재하지 않는 신청 내역입니다."));

        if (!enrollment.getMember().getUsername().equals(username)) {
            throw new org.springframework.security.access.AccessDeniedException("본인의 신청만 취소할 수 있습니다.");
        }

        Post post = enrollment.getPost();
        post.setAppliedCount(post.getAppliedCount() - 1); // save() 없이 변경 감지로 UPDATE
        enrollmentRepository.delete(enrollment);

        
// [12주차 연습 ①] 취소 후 남은 자리 실시간 갱신 및 글쓴
// 이 알림
        eventPublisher.publishEvent(SeatMessage.from(post));

        String writer = post.getAuthor().getUsername();
        if (!writer.equals(username)) {
            eventPublisher.publishEvent(new Notification(
                    writer,
                    enrollment.getMember().getName() + "님이 '" + post.getTitle() + "' 신청을 취소했습니다.",
                    post.getId()
            ));
        }


    }
    
}