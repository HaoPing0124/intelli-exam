package cn.intelliexam.common;

import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.core.type.TypeReference;
import java.util.List;
import java.util.Map;

@Component
public class Json {
    private final JsonMapper mapper;
    public Json(JsonMapper mapper){this.mapper=mapper;}
    public String write(Object value){return mapper.writeValueAsString(value);}
    public <T>T read(String content,Class<T> type){return mapper.readValue(content,type);}
    public <T>T read(String content,TypeReference<T> type){return mapper.readValue(content,type);}
    public List<String> strings(String json){return read(json,new TypeReference<>(){});}
    public Map<String,Object> object(String json){return read(json,new TypeReference<>(){});}
    public <T>T convert(Object value,Class<T> type){return mapper.convertValue(value,type);}
}
