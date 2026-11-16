package com.cppcraft.studio.templates

data class ProjectTemplate(
    val id: String,
    val name: String,
    val description: String,
    val badge: String,
    val files: Map<String, String>,
)

private val helloWorld = """
#include <iostream>

int main() {
    std::cout << "Hello, C++ 工坊!" << std::endl;
    return 0;
}
""".trimStart()

private val calculator = """
#include <iostream>
#include <string>
#include <cmath>
#include <stdexcept>

// 一个支持四则运算和幂运算的表达式计算器
class Calculator {
public:
    double evaluate(const std::string &expr) {
        pos_ = 0;
        text_ = expr;
        double value = parseExpression();
        skipSpaces();
        if (pos_ != text_.size()) throw std::runtime_error("无法解析的字符: " + text_.substr(pos_));
        return value;
    }

private:
    std::string text_;
    size_t pos_ = 0;

    void skipSpaces() {
        while (pos_ < text_.size() && std::isspace(static_cast<unsigned char>(text_[pos_]))) ++pos_;
    }

    bool accept(char c) {
        skipSpaces();
        if (pos_ < text_.size() && text_[pos_] == c) { ++pos_; return true; }
        return false;
    }

    double parseExpression() {
        double value = parseTerm();
        while (true) {
            if (accept('+')) value += parseTerm();
            else if (accept('-')) value -= parseTerm();
            else return value;
        }
    }

    double parseTerm() {
        double value = parseFactor();
        while (true) {
            if (accept('*')) value *= parseFactor();
            else if (accept('/')) value /= parseFactor();
            else return value;
        }
    }

    double parseFactor() {
        skipSpaces();
        if (accept('-')) return -parseFactor();
        if (accept('(')) {
            double value = parseExpression();
            if (!accept(')')) throw std::runtime_error("缺少右括号");
            return applyPower(value);
        }
        double value = 0;
        size_t start = pos_;
        while (pos_ < text_.size() && (std::isdigit(static_cast<unsigned char>(text_[pos_])) || text_[pos_] == '.')) ++pos_;
        if (start == pos_) throw std::runtime_error("期望一个数字");
        value = std::stod(text_.substr(start, pos_ - start));
        return applyPower(value);
    }

    double applyPower(double base) {
        if (accept('^')) return std::pow(base, parseFactor());
        return base;
    }
};

int main() {
    Calculator calc;
    std::cout << "=== C++ 表达式计算器 ===" << std::endl;
    std::cout << "支持 + - * / ^ 和括号，输入 q 退出" << std::endl;
    std::string line;
    while (true) {
        std::cout << "> " << std::flush;
        if (!std::getline(std::cin, line)) break;
        if (line == "q" || line == "quit") break;
        try {
            std::cout << "= " << calc.evaluate(line) << std::endl;
        } catch (const std::exception &e) {
            std::cout << "错误: " << e.what() << std::endl;
        }
    }
    return 0;
}
""".trimStart()

private val guessNumber = """
#include <iostream>
#include <random>

int main() {
    std::random_device rd;
    std::mt19937 gen(rd());
    std::uniform_int_distribution<int> dist(1, 100);
    int secret = dist(gen);
    int tries = 0;
    std::cout << "我想好了一个 1~100 的数字，来猜猜看！" << std::endl;
    while (true) {
        std::cout << "请输入你的猜测: " << std::flush;
        int guess = 0;
        if (!(std::cin >> guess)) break;
        ++tries;
        if (guess < secret) std::cout << "小了一点" << std::endl;
        else if (guess > secret) std::cout << "大了一点" << std::endl;
        else {
            std::cout << "恭喜，猜对了！一共猜了 " << tries << " 次。" << std::endl;
            break;
        }
    }
    return 0;
}
""".trimStart()

private val multiFileMain = """
#include <iostream>
#include "shape.h"

int main() {
    Circle circle(2.0);
    Rectangle rect(3.0, 4.0);
    Shape *shapes[] = {&circle, &rect};

    std::cout << "== 多文件工程示例 ==" << std::endl;
    for (Shape *s : shapes) {
        std::cout << s->name() << " 面积 = " << s->area() << std::endl;
    }
    return 0;
}
""".trimStart()

private val multiFileShapeH = """
#pragma once
#include <string>

class Shape {
public:
    virtual ~Shape() = default;
    virtual double area() const = 0;
    virtual std::string name() const = 0;
};

class Circle : public Shape {
public:
    explicit Circle(double r);
    double area() const override;
    std::string name() const override;
private:
    double r_;
};

class Rectangle : public Shape {
public:
    Rectangle(double w, double h);
    double area() const override;
    std::string name() const override;
private:
    double w_, h_;
};
""".trimStart()

private val multiFileShapeCpp = """
#include "shape.h"
#include <cmath>

constexpr double PI = 3.14159265358979323846;

Circle::Circle(double r) : r_(r) {}
double Circle::area() const { return PI * r_ * r_; }
std::string Circle::name() const { return "圆形"; }

Rectangle::Rectangle(double w, double h) : w_(w), h_(h) {}
double Rectangle::area() const { return w_ * h_; }
std::string Rectangle::name() const { return "矩形"; }
""".trimStart()

private val diagnosticsDemo = """
#include <iostream>
#include <vector>

// 这个示例故意包含几个编译器错误和警告，
// 用来演示错误列表和行号跳转功能。
int main() {
    int number = "这不是整数";        // 类型错误
    std::vector<int> values;
    int unused = 42;                  // 未使用变量（-Wall 警告）

    for (int i = 0; i <= values.size(); ++i) {   // 有符号/无符号比较警告
        std::cout << values[i] << std::endl;
    }

    std::cout << number << std::endl
    return 0;                          // 缺少分号
}
""".trimStart()

val templates: List<ProjectTemplate> = listOf(
    ProjectTemplate(
        id = "hello",
        name = "Hello World",
        description = "最小的 C++ 控制台程序，验证工具链是否工作",
        badge = "入门",
        files = mapOf("main.cpp" to helloWorld),
    ),
    ProjectTemplate(
        id = "calculator",
        name = "表达式计算器",
        description = "递归下降解析器：自制的四则运算计算器",
        badge = "经典",
        files = mapOf("main.cpp" to calculator),
    ),
    ProjectTemplate(
        id = "guess",
        name = "猜数字游戏",
        description = "随机数 + 交互式标准输入输出",
        badge = "交互",
        files = mapOf("main.cpp" to guessNumber),
    ),
    ProjectTemplate(
        id = "multifile",
        name = "多文件工程",
        description = "头文件 + 多个源文件 + 继承与多态",
        badge = "工程",
        files = mapOf(
            "main.cpp" to multiFileMain,
            "shape.h" to multiFileShapeH,
            "shape.cpp" to multiFileShapeCpp,
        ),
    ),
    ProjectTemplate(
        id = "diagnostics",
        name = "错误演示",
        description = "包含语法/类型错误，演示诊断列表与跳转",
        badge = "演示",
        files = mapOf("main.cpp" to diagnosticsDemo),
    ),
)

fun templateById(id: String): ProjectTemplate = templates.firstOrNull { it.id == id } ?: templates.first()
