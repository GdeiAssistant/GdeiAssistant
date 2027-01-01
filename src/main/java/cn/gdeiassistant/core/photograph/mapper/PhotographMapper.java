package cn.gdeiassistant.core.photograph.mapper;

import cn.gdeiassistant.common.pojo.entity.PhotographLike;
import cn.gdeiassistant.core.photograph.pojo.entity.PhotographCommentEntity;
import cn.gdeiassistant.core.photograph.pojo.entity.PhotographEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

public interface PhotographMapper {

    @Select("select p.id,p.title,p.content,p.count,p.type,p.username,p.create_time," +
            " count(distinct pl.like_id)as like_count,count(distinct pc.comment_id) as comment_count," +
            " sum(distinct CASE WHEN pl.username=#{username} THEN 1 ELSE 0 END) as liked" +
            " from photograph p" +
            " left join photograph_like pl on p.id=pl.photo_id" +
            " left join photograph_comment pc on p.id=pc.photo_id" +
            " where type=#{type} group by p.id order by p.id limit #{start},#{size}")
    @Results(id = "Photograph", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "title", column = "title"),
            @Result(property = "content", column = "content"),
            @Result(property = "count", column = "count"),
            @Result(property = "type", column = "type"),
            @Result(property = "username", column = "username"),
            @Result(property = "createTime", column = "create_time"),
            @Result(property = "liked", column = "liked"),
            @Result(property = "likeCount", column = "like_count"),
            @Result(property = "commentCount", column = "comment_count")
    })
    List<PhotographEntity> selectPhotograph(@Param("start") int start, @Param("size") int size
            , @Param("type") int type, @Param("username") String username);

    @Select("select p.id,p.title,p.content,p.count,p.type,p.username,p.create_time," +
            " count(distinct pl.like_id)as like_count,count(distinct pc.comment_id) as comment_count," +
            " sum(distinct CASE WHEN pl.username=#{username} THEN 1 ELSE 0 END) as liked" +
            " from photograph p" +
            " left join photograph_like pl on p.id=pl.photo_id" +
            " left join photograph_comment pc on p.id=pc.photo_id" +
            " where p.username=#{username} group by p.id order by p.id desc limit #{start},#{size}")
    @ResultMap("Photograph")
    List<PhotographEntity> selectPhotographByUsername(@Param("start") int start, @Param("size") int size, @Param("username") String username);

    @Select("select p.id,p.title,p.content,p.count,p.type,p.username,p.create_time," +
            " count(distinct pl.like_id)as like_count,count(distinct pc.comment_id) as comment_count," +
            " sum(distinct CASE WHEN pl.username=#{username} THEN 1 ELSE 0 END) as liked" +
            " from photograph p" +
            " left join photograph_like pl on p.id=pl.photo_id" +
            " left join photograph_comment pc on p.id=pc.photo_id" +
            " where p.id=#{id} group by p.id")
    @Results(id = "PhotographContent", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "title", column = "title"),
            @Result(property = "content", column = "content"),
            @Result(property = "count", column = "count"),
            @Result(property = "type", column = "type"),
            @Result(property = "username", column = "username"),
            @Result(property = "createTime", column = "create_time"),
            @Result(property = "liked", column = "liked"),
            @Result(property = "likeCount", column = "like_count"),
            @Result(property = "commentCount", column = "comment_count"),
            @Result(property = "photographCommentList", column = "id", javaType = List.class
                    , many = @Many(select = "selectPhotographCommentByPhotoId"))
    })
    List<PhotographEntity> selectPhotographByIdAndUsername(@Param("id") int id, @Param("username") String username);

    @Select("select IFNULL(sum(count),0) as count from photograph")
    @ResultType(Integer.class)
    Integer selectPhotographImageCount();

    @Insert("insert into photograph (title,content,count,type,username,create_time) values(#{title},#{content},#{count},#{type},#{username},now())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertPhotograph(PhotographEntity photograph);

    @Select("select pc.comment_id,pc.photo_id,pc.comment,pc.username,p.nickname,pc.create_time from photograph_comment pc" +
            " inner join profile p on pc.username=p.username where photo_id=#{id}")
    @Results(id = "PhotographComment", value = {
            @Result(property = "commentId", column = "comment_id"),
            @Result(property = "photoId", column = "photo_id"),
            @Result(property = "comment", column = "comment"),
            @Result(property = "username", column = "username"),
            @Result(property = "nickname", column = "nickname"),
            @Result(property = "createTime", column = "create_time")
    })
    List<PhotographCommentEntity> selectPhotographCommentByPhotoId(int id);

    @Select("select count(comment_id) from photograph_comment")
    @ResultType(Integer.class)
    Integer selectPhotographCommentCount();

    @Insert("insert into photograph_comment (photo_id,comment,username,create_time) values(#{photoId},#{comment},#{username},now())")
    @Options(useGeneratedKeys = true, keyProperty = "commentId", keyColumn = "comment_id")
    void insertPhotographComment(PhotographCommentEntity photographComment);

    @Select("select pc.comment_id,pc.photo_id,pc.comment,pc.username,p.nickname,pc.create_time from photograph_comment pc " +
            "inner join photograph ph on pc.photo_id=ph.id inner join profile p on pc.username=p.username " +
            "where ph.username=#{username} and pc.username!=#{username} order by pc.create_time desc, pc.comment_id desc limit #{start},#{size}")
    @ResultMap("PhotographComment")
    List<PhotographCommentEntity> selectReceivedPhotographCommentPage(@Param("username") String username,
            @Param("start") int start, @Param("size") int size);

    @Select("select count(like_id) from photograph_like")
    @ResultType(Integer.class)
    Integer selectPhotographLikeCount();

    @Select("select count(like_id) from photograph_like where photo_id=#{id} and username=#{username}")
    @ResultType(Integer.class)
    Integer selectPhotographLikeCountByPhotoIdAndUsername(@Param("id") int id, @Param("username") String username);

    @Select("select pl.like_id,pl.photo_id,pl.username,pl.create_time from photograph_like pl " +
            "inner join photograph ph on pl.photo_id=ph.id where ph.username=#{username} and pl.username!=#{username} " +
            "order by pl.create_time desc, pl.like_id desc limit #{start},#{size}")
    @Results(id = "PhotographLike", value = {
            @Result(property = "likeId", column = "like_id"),
            @Result(property = "photoId", column = "photo_id"),
            @Result(property = "username", column = "username"),
            @Result(property = "createTime", column = "create_time")
    })
    List<PhotographLike> selectReceivedPhotographLikePage(@Param("username") String username,
            @Param("start") int start, @Param("size") int size);

    @Insert("insert ignore into photograph_like (photo_id,username,create_time) values(#{id},#{username},now())")
    int insertPhotographLike(@Param("id") int id, @Param("username") String username);

    @Select("select count(id) from photograph where id=#{id}")
    @ResultType(Integer.class)
    Integer selectPhotographCountById(@Param("id") int id);

    @Delete("delete from photograph where id=#{id}")
    void deletePhotograph(@Param("id") int id);

    @Update("update photograph set username=#{newUsername} where username=#{oldUsername}")
    void anonymizeUsername(@Param("oldUsername") String oldUsername, @Param("newUsername") String newUsername);

    @Update("update photograph_comment set username=#{newUsername} where username=#{oldUsername}")
    void anonymizeComments(@Param("oldUsername") String oldUsername, @Param("newUsername") String newUsername);

    @Update("update photograph_like set username=#{newUsername} where username=#{oldUsername}")
    void anonymizeLikes(@Param("oldUsername") String oldUsername, @Param("newUsername") String newUsername);

    // Report queue summary: public title/body only.
    @Select("<script>" +
            "select id, title as title, content as text from photograph where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectReportSummaries(@Param("ids") List<Integer> ids);
}
