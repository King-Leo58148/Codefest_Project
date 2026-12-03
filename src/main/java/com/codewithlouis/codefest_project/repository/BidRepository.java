package com.codewithlouis.codefest_project.repository;


import com.codewithlouis.codefest_project.model.Bid;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BidRepository extends JpaRepository<Bid, Integer> {
    List<Bid> findByPitchId(Integer pitchId);

    @org.springframework.data.jpa.repository.Query("SELECT b.pitch.id FROM Bid b WHERE b.id = :id")
    java.util.Optional<Integer> findPitchIdByBidId(@org.springframework.data.repository.query.Param("id") Integer id);

    List<Bid> findByInvestorEmail(String email);
}