package zm.kalulu.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.domain.*;
import zm.kalulu.repo.RatingRepository;
import zm.kalulu.repo.RestaurantRepository;
import zm.kalulu.repo.UserRepository;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

/** Stars after an order: customers rate drivers and restaurants, drivers and restaurants rate customers. */
@Service
public class RatingService {
    private final RatingRepository ratings;
    private final UserRepository users;
    private final RestaurantRepository restaurants;
    private final OrderService orderService;

    public RatingService(RatingRepository ratings, UserRepository users, RestaurantRepository restaurants,
                         OrderService orderService) {
        this.ratings = ratings;
        this.users = users;
        this.restaurants = restaurants;
        this.orderService = orderService;
    }

    @Transactional
    public Views.OrderView rate(User rater, Long orderId, Requests.Rate r) {
        Order o = orderService.find(orderId);
        if (!orderService.canRate(o, rater).contains(r.target())) {
            boolean finished = o.getStatus() == OrderStatus.DELIVERED || o.getStatus() == OrderStatus.COMPLETED;
            if (!finished) throw ApiException.bad("You can rate once the order is finished");
            if (ratings.existsByOrderAndRaterAndTarget(o, rater, r.target())) {
                throw ApiException.conflict("You already rated this");
            }
            throw ApiException.forbidden("You can't rate this for this order");
        }
        Rating rating = new Rating();
        rating.setOrder(o);
        rating.setRater(rater);
        rating.setTarget(r.target());
        rating.setStars(r.stars());
        rating.setComment(r.comment() == null || r.comment().isBlank() ? null : r.comment().trim());
        ratings.save(rating);

        switch (r.target()) {
            case DRIVER -> {
                o.getDriver().addRating(r.stars());
                users.save(o.getDriver());
            }
            case RESTAURANT -> {
                o.getRestaurant().addRating(r.stars());
                restaurants.save(o.getRestaurant());
            }
            case CUSTOMER -> {
                o.getCustomer().addRating(r.stars());
                users.save(o.getCustomer());
            }
        }
        return orderService.toView(o, rater);
    }
}
