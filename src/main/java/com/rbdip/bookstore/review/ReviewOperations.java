package com.rbdip.bookstore.review;

import java.util.List;

public interface ReviewOperations {

    Long addReview(Long productId, String authorName, Integer rating, String comment);

    List<ReviewDetails> listReviews(Long productId);

    record ReviewDetails(String authorName, Integer rating, String comment) {
    }
}
