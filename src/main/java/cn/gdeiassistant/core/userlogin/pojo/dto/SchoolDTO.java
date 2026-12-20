package cn.gdeiassistant.core.userlogin.pojo.dto;

import java.util.List;

public record SchoolDTO(String id, String name, List<String> capabilities, boolean isDefault, boolean experimental) { }
