package cn.intelliexam.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableId;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface ConfigMapper extends BaseMapper<ConfigMapper.Config> {
    @TableName("sys_config")
    class Config {
        @TableId public String configKey;
        public String configValue;
        public String description;
        public int version;
    }

    @Select("select config_key,config_value,description,version from sys_config order by config_key")
    List<Config> settings();
}
