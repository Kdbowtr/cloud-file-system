package com.cloudfile.util;

import java.io.IOException;
import java.io.InputStream;

/**
 * 有界输入流 - 限制只能读取指定长度的字节，防止读取超出目标长度的内容
 * 适用于需要精确控制读取字节数的场景（如文件分片、固定长度数据读取）
 */
public class BoundedInputStream extends InputStream {

    // 原始输入流
    private final InputStream rawStream;
    // 剩余可读取的字节数
    private long remaining;

    /**
     * 构造函数
     * @param rawStream 原始输入流
     * @param contentLength 允许读取的总字节长度
     * @throws IllegalArgumentException 当输入流为null或长度为负数时抛出
     */
    public BoundedInputStream(InputStream rawStream, long contentLength) {
        if (rawStream == null) {
            throw new IllegalArgumentException("原始输入流不能为null");
        }
        if (contentLength < 0) {
            throw new IllegalArgumentException("内容长度不能为负数: " + contentLength);
        }
        this.rawStream = rawStream;
        this.remaining = contentLength;
    }

    /**
     * 读取单个字节
     * @return 读取的字节（0-255），如果剩余字节为0则返回-1
     * @throws IOException 读取流时发生IO异常
     */
    @Override
    public int read() throws IOException {
        // 剩余字节为0时，直接返回-1表示流结束
        if (remaining <= 0) {
            return -1;
        }
        // 读取一个字节并减少剩余计数
        int readByte = rawStream.read();
        if (readByte != -1) {
            remaining--;
        }
        return readByte;
    }

    /**
     * 读取字节到数组中
     * @param b 目标字节数组
     * @param off 数组起始偏移量
     * @param len 期望读取的字节数
     * @return 实际读取的字节数，无数据时返回-1
     * @throws IOException 读取流时发生IO异常
     */
    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        // 校验参数合法性（遵循InputStream的规范）
        if (b == null) {
            throw new NullPointerException("字节数组不能为null");
        }
        if (off < 0 || len < 0 || len > b.length - off) {
            throw new IndexOutOfBoundsException("数组偏移量或长度不合法");
        }
        // 剩余字节为0时返回-1
        if (remaining <= 0) {
            return -1;
        }

        // 计算实际可读取的字节数（不超过剩余长度和请求长度）
        int toRead = (int) Math.min(len, remaining);
        // 从原始流读取数据
        int bytesRead = rawStream.read(b, off, toRead);

        // 只有成功读取到字节时，才减少剩余计数
        if (bytesRead > 0) {
            remaining -= bytesRead;
        }
        return bytesRead;
    }

    /**
     * 关闭流
     * @throws IOException 关闭流时发生IO异常
     */
    @Override
    public void close() throws IOException {
        // 关闭原始流（确保资源释放）
        rawStream.close();
    }

    // 可选：获取剩余可读取的字节数（方便外部监控）
    public long getRemaining() {
        return remaining;
    }

    // 可选：重置剩余字节数（适用于需要重新读取的场景）
    public void resetRemaining(long contentLength) {
        if (contentLength < 0) {
            throw new IllegalArgumentException("内容长度不能为负数: " + contentLength);
        }
        this.remaining = contentLength;
    }
}