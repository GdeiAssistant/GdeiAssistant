package cn.gdeiassistant.core.admin.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 举报工单中"被举报内容"摘要的只读批量查询。
 *
 * <p>只投影审核需要的公开字段：不查询手机号、学号、真实姓名、联系方式、取件码、地址或私密图片地址。
 * 每类目标一次批量查询，避免按举报逐条回表。</p>
 *
 * <p>{@code state + 0} 用于保留 tinyint(1) 的 0/1/2/3 语义：MySQL Connector/J 可能把
 * tinyint(1) 的 {@code getObject} 结果映射为 Boolean，从而丢失 2/3 的差异。</p>
 */
public interface AdminReportContentMapper {

    @Select("<script>" +
            "select id as id, content as text, state + 0 as state from secret_content where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectSecretSummaries(@Param("ids") List<Integer> ids);

    @Select("<script>" +
            "select id as id, content as text from express where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectExpressSummaries(@Param("ids") List<Integer> ids);

    @Select("<script>" +
            "select id as id, name as title, description as text, state + 0 as state from ershou where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectMarketplaceSummaries(@Param("ids") List<Integer> ids);

    @Select("<script>" +
            "select id as id, name as title, description as text, state + 0 as state from lostandfound where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectLostAndFoundSummaries(@Param("ids") List<Integer> ids);

    @Select("<script>" +
            "select id as id, topic as title, content as text from topic where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectTopicSummaries(@Param("ids") List<Integer> ids);

    @Select("<script>" +
            "select id as id, title as title, content as text from photograph where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectPhotographSummaries(@Param("ids") List<Integer> ids);

    @Select("<script>" +
            "select order_id as id, name as title, state + 0 as state from delivery_order where order_id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectDeliverySummaries(@Param("ids") List<Integer> ids);

    @Select("<script>" +
            "select profile_id as id, nickname as title, content as text, state + 0 as state from dating_profile where profile_id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectDatingSummaries(@Param("ids") List<Integer> ids);

    @Select("<script>" +
            "select username as id, nickname as title from profile where username in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectSocialSummaries(@Param("ids") List<String> ids);
}
