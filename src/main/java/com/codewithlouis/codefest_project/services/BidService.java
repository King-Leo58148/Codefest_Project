package com.codewithlouis.codefest_project.services;

import com.codewithlouis.codefest_project.exceptions.BusinessRuleException;
import com.codewithlouis.codefest_project.exceptions.NotFoundException;
import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.repository.BidRepository;
import com.codewithlouis.codefest_project.repository.PitchRepository;
import com.codewithlouis.codefest_project.repository.UserRepository;
import com.codewithlouis.codefest_project.request.BidRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.codewithlouis.codefest_project.model.DealStatus;
import com.codewithlouis.codefest_project.repository.DealRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BidService {

    private final BidRepository bidRepository;
    private final PitchRepository pitchRepository;
    private final DealService dealService;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final DealRepository dealRepository;

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    public Bid placeBid(Integer pitchId, BidRequest request) {
        User investor = getCurrentUser();

        if (!investor.isGhanaCardVerified() || !investor.isMomoVerified()) {
            throw new BusinessRuleException("Please complete verification process.");
        }

        Pitch pitch = pitchRepository.findById(pitchId)
                .orElseThrow(() -> new NotFoundException("Pitch not found"));

        if (pitch.getOwner().getEmail().equals(investor.getEmail())) {
            throw new BusinessRuleException("You cannot bid on your own pitch");
        }

        if (investor.getRole() != Role.INVESTOR && investor.getRole() != Role.BOTH) {
            throw new BusinessRuleException("Only investors can place a bid");
        }

        if (pitch.getStatus() != PitchStatus.LIVE) {
            throw new BusinessRuleException("This pitch is not accepting bids");
        }

        requireNoOpenDeal(pitch.getId());
        RevenueShare.requireRepaysSomething(request.getReturnType(), request.getReturnValue(), pitch.getMonthlyIncome());

        Bid bid = new Bid();
        bid.setPitch(pitch);
        bid.setInvestor(investor);
        bid.setAmount(request.getAmount());
        bid.setReturnType(request.getReturnType());
        bid.setReturnValue(request.getReturnValue());
        bid.setTimelineMonths(request.getTimelineMonths());
        bid.setNote(request.getNote());
        bid.setStatus(BidStatus.PENDING);
        bid.setLastOfferById(investor.getId());

        // Save first so bid.getId() is not null
        Bid saved = bidRepository.save(bid);

        notificationService.createNotification(
                pitch.getOwner(),
                NotificationType.BID_RECEIVED,
                "New Bid Received",
                investor.getName() + " placed a bid of GHS " + request.getAmount() + " on your pitch",
                saved.getId()
        );

        return saved;
    }

    /** The pitch owner and admins see every bid; an investor sees only their own. */
    public List<Bid> getBidsForPitch(Integer pitchId) {
        User user = getCurrentUser();
        Pitch pitch = pitchRepository.findById(pitchId)
                .orElseThrow(() -> new NotFoundException("Pitch not found"));
        List<Bid> all = bidRepository.findByPitchId(pitchId);
        if (user.getRole() == Role.ADMIN || pitch.getOwner().getEmail().equals(user.getEmail())) {
            return all;
        }
        if (user.getRole() == Role.OWNER) {
            throw new AccessDeniedException("You are not the owner of this pitch");
        }
        return all.stream()
                .filter(bid -> bid.getInvestor().getEmail().equals(user.getEmail()))
                .toList();
    }

    public List<Bid> getMyBids() {
        User investor = getCurrentUser();
        return bidRepository.findByInvestorEmail(investor.getEmail());
    }

    @Transactional
    public Bid counterBid(Integer bidId, BidRequest request) {
        User currentUser = getCurrentUser();
        Pitch pitch = lockPitchOf(bidId);
        Bid bid = requireBid(bidId);
        requireParty(bid, currentUser);
        requireOpenForNegotiation(bid, pitch);
        RevenueShare.requireRepaysSomething(request.getReturnType(), request.getReturnValue(), pitch.getMonthlyIncome());

        bid.setAmount(request.getAmount());
        bid.setReturnType(request.getReturnType());
        bid.setReturnValue(request.getReturnValue());
        bid.setTimelineMonths(request.getTimelineMonths());
        bid.setNote(request.getNote());
        bid.setStatus(BidStatus.COUNTERED);
        bid.setLastOfferById(currentUser.getId());

        notificationService.createNotification(
                otherParty(bid, currentUser),
                NotificationType.BID_COUNTERED,
                "Counter Offer Received",
                currentUser.getName() + " sent a counter offer on " + pitch.getBusinessName(),
                bid.getId()
        );

        return bidRepository.save(bid);
    }

    /** Accepts the current terms. Only the side that did not propose them may do so. */
    @Transactional
    public Bid acceptBid(Integer bidId) {
        User currentUser = getCurrentUser();
        Pitch pitch = lockPitchOf(bidId);
        Bid bid = requireBid(bidId);
        requireParty(bid, currentUser);

        Integer proposer = bid.getLastOfferById() != null ? bid.getLastOfferById() : bid.getInvestor().getId();
        if (proposer.equals(currentUser.getId())) {
            throw new AccessDeniedException("The other side has to accept your offer");
        }
        requireOpenForNegotiation(bid, pitch);
        RevenueShare.requireRepaysSomething(bid.getReturnType(), bid.getReturnValue(), pitch.getMonthlyIncome());

        bid.setStatus(BidStatus.ACCEPTED);
        bidRepository.save(bid);
        rejectOtherBids(pitch, bid);
        dealService.createDeal(bidId);

        notificationService.createNotification(
                otherParty(bid, currentUser),
                NotificationType.BID_ACCEPTED,
                "Bid Accepted",
                "The offer on " + pitch.getBusinessName() + " has been accepted. Go to deal room.",
                bid.getId()
        );

        return bid;
    }

    /** The owner may turn down a bid; the investor may turn down a counter or withdraw. */
    @Transactional
    public Bid rejectBid(Integer bidId) {
        User currentUser = getCurrentUser();
        Pitch pitch = lockPitchOf(bidId);
        Bid bid = requireBid(bidId);
        requireParty(bid, currentUser);
        requireUndecided(bid);

        bid.setStatus(BidStatus.REJECTED);

        notificationService.createNotification(
                otherParty(bid, currentUser),
                NotificationType.BID_REJECTED,
                "Bid Rejected",
                "The offer on " + pitch.getBusinessName() + " was rejected.",
                bid.getId()
        );

        return bidRepository.save(bid);
    }

    /** Serialises every decision about one pitch. Must run before the bid is first read. */
    private Pitch lockPitchOf(Integer bidId) {
        Integer pitchId = bidRepository.findPitchIdByBidId(bidId)
                .orElseThrow(() -> new NotFoundException("Bid not found"));
        return pitchRepository.findByIdForUpdate(pitchId)
                .orElseThrow(() -> new NotFoundException("Pitch not found"));
    }

    private Bid requireBid(Integer bidId) {
        return bidRepository.findById(bidId)
                .orElseThrow(() -> new NotFoundException("Bid not found"));
    }

    private void requireParty(Bid bid, User user) {
        if (!bid.getPitch().getOwner().getEmail().equals(user.getEmail())
                && !bid.getInvestor().getEmail().equals(user.getEmail())) {
            throw new AccessDeniedException("You are not part of this bid");
        }
    }

    private User otherParty(Bid bid, User user) {
        return user.getEmail().equals(bid.getInvestor().getEmail())
                ? bid.getPitch().getOwner()
                : bid.getInvestor();
    }

    private void requireUndecided(Bid bid) {
        if (bid.getStatus() != BidStatus.PENDING && bid.getStatus() != BidStatus.COUNTERED) {
            throw new BusinessRuleException("This bid has already been decided");
        }
    }

    private void requireOpenForNegotiation(Bid bid, Pitch pitch) {
        requireUndecided(bid);
        if (pitch.getStatus() != PitchStatus.LIVE) {
            throw new BusinessRuleException("This pitch is not accepting bids");
        }
        requireNoOpenDeal(pitch.getId());
    }

    private void requireNoOpenDeal(Integer pitchId) {
        if (dealRepository.existsByPitchIdAndStatusNot(pitchId, DealStatus.CANCELLED)) {
            throw new BusinessRuleException("This pitch already has a deal in progress");
        }
    }

    private void rejectOtherBids(Pitch pitch, Bid accepted) {
        for (Bid other : bidRepository.findByPitchId(pitch.getId())) {
            if (other.getId().equals(accepted.getId())
                    || (other.getStatus() != BidStatus.PENDING && other.getStatus() != BidStatus.COUNTERED)) {
                continue;
            }
            other.setStatus(BidStatus.REJECTED);
            bidRepository.save(other);
            notificationService.createNotification(
                    other.getInvestor(),
                    NotificationType.BID_REJECTED,
                    "Bid Rejected",
                    "Another offer on " + pitch.getBusinessName() + " was accepted.",
                    other.getId()
            );
        }
    }
}
