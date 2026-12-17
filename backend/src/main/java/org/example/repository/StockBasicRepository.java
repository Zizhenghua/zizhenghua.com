package org.example.repository;

import org.example.model.StockBasic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StockBasicRepository extends JpaRepository<StockBasic, String> {

    @Query("SELECT s FROM StockBasic s ORDER BY s.code ASC")
    List<StockBasic> findAllOrderByCode();

    @Query(value = "SELECT * FROM stock_basic ORDER BY code ASC LIMIT :size OFFSET :offset", nativeQuery = true)
    List<StockBasic> findAllOrderByCodeWithOffset(@Param("offset") int offset, @Param("size") int size);

    @Query(value = "SELECT * FROM stock_basic WHERE code LIKE CONCAT('%', :keyword, '%') OR name LIKE CONCAT('%', :keyword, '%') ORDER BY code ASC LIMIT :size OFFSET :offset", nativeQuery = true)
    List<StockBasic> searchByKeyword(@Param("keyword") String keyword,
                                     @Param("offset") int offset,
                                     @Param("size") int size);

    @Query(value = "SELECT COUNT(*) FROM stock_basic WHERE code LIKE CONCAT('%', :keyword, '%') OR name LIKE CONCAT('%', :keyword, '%')", nativeQuery = true)
    long countByKeyword(@Param("keyword") String keyword);
}