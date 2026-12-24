/**
 * @file src/router_push.h
 * @brief Gets the first messages of a connection back through a home router without delay.
 */
#pragma once

// standard includes
#include <array>
#include <cstdint>
#include <functional>
#include <thread>

// lib includes
#include <boost/asio.hpp>

namespace router_push {
  /**
   * @brief Answers waves of tiny packets with waves of tiny packets.
   *
   * A Wi-Fi router may hold packets back to pass them on in groups: every 10 ms, or as soon as it has 32. While our app connects,
   * it sends 32 tiny ones every few ms (RouterPush.java). As many go back, and take what the PC answered along with them.
   * Never more than came in, so nobody can use it to flood somebody else, and never to an answer, so two PCs can't keep each other busy.
   */
  class answers_t {
  public:
    using allowed_t = std::function<bool(const boost::asio::ip::address &)>;

    /// @param allowed who gets answers. Asked once per sender in a row.
    answers_t(const boost::asio::ip::udp::endpoint &at, allowed_t allowed);
    ~answers_t();

    /// Why it isn't listening, if it isn't. Connecting works without it.
    boost::system::error_code failed;

    /// Where it listens.
    std::uint16_t port() const;

  private:
    void receive();
    void received(std::size_t size);

    allowed_t allowed;
    boost::asio::io_context io;
    boost::asio::ip::udp::socket socket {io};
    boost::asio::ip::udp::endpoint from, asker;
    std::array<char, 16> packet {};
    std::size_t asked = 0;
    bool answers = false;
    std::thread worker;
  };
}  // namespace router_push
