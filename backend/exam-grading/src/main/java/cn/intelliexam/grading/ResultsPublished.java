package cn.intelliexam.grading;

/** 成绩公布或已公布结果更正时，在同一事务内通知错题与统计模块。 */
public record ResultsPublished(long examId,int version){}
