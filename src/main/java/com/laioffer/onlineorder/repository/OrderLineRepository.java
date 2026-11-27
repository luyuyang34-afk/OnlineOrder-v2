package com.laioffer.onlineorder.repository;


import com.laioffer.onlineorder.entity.OrderLineEntity;
import org.springframework.data.repository.ListCrudRepository;

import java.util.Collection;
import java.util.List;


public interface OrderLineRepository extends ListCrudRepository<OrderLineEntity, Long> {


    List<OrderLineEntity> findAllByOrderIdIn(Collection<Long> orderIds);
}
