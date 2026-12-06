package com.rbdip.bookstore.review;

import java.util.List;
import org.springframework.stereotype.Service;

@Service
class ReviewService implements ReviewOperations {

    private final ReviewRepository reviewRepository;

    ReviewService(ReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    @Override
    public Long addReview(Long productId, String authorName, Integer rating, String comment) {
        Review review = new Review(productId, authorName == null ? "anonymous" : authorName, rating, comment);
        return reviewRepository.save(review).getId();
    }

    @Override
    public List<ReviewDetails> listReviews(Long productId) {
        return reviewRepository.findByProductId(productId).stream()
                .map(review -> new ReviewDetails(
                        review.getAuthorName(), review.getRating(), review.getComment() == null ? "" : review.getComment()))
                .toList();
    }
}
